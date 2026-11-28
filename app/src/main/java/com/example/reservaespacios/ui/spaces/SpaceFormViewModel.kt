package com.example.reservaespacios.ui.spaces

import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.reservaespacios.AppContainer
import com.example.reservaespacios.data.SpaceDeleteResult
import com.example.reservaespacios.data.SpaceRepository
import com.example.reservaespacios.data.SpaceSaveResult
import com.example.reservaespacios.model.Equipment
import com.example.reservaespacios.model.EquipmentStatus
import com.example.reservaespacios.model.Space
import com.example.reservaespacios.nativeres.PhotoStorage
import com.example.reservaespacios.validation.SpaceValidators
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class SpaceFormViewModel(
    private val spaceRepository: SpaceRepository = AppContainer.spaceRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(initialState())
    val uiState: StateFlow<SpaceFormUiState> = _uiState.asStateFlow()

    init {
        // Mantiene al día el listado de espacios registrados (y la validación de código duplicado).
        spaceRepository.spaces
            .onEach { spaces -> update { it.copy(registeredSpaces = spaces) } }
            .launchIn(viewModelScope)
    }

    fun onEvent(event: SpaceFormEvent) {
        when (event) {
            is SpaceFormEvent.CodeChanged -> update { it.copy(code = event.value, submitError = null) }
            is SpaceFormEvent.NameChanged -> update { it.copy(name = event.value) }
            is SpaceFormEvent.CapacityChanged -> update { it.copy(capacity = event.value) }
            is SpaceFormEvent.LocationChanged -> update { it.copy(location = event.value) }
            is SpaceFormEvent.FieldBlurred -> update { it.copy(touched = it.touched + event.field) }
            is SpaceFormEvent.EquipmentNameChanged ->
                update { it.copy(equipmentName = event.value, equipmentError = null) }
            is SpaceFormEvent.EquipmentStatusSelected -> update { it.copy(equipmentStatus = event.status) }
            SpaceFormEvent.AddEquipment -> addEquipment()
            is SpaceFormEvent.PhotoTaken -> {
                discardUnsavedPhoto() // reemplaza la foto anterior
                update { it.copy(photoPath = event.path) }
            }
            SpaceFormEvent.PhotoRemoved -> {
                discardUnsavedPhoto()
                update { it.copy(photoPath = null) }
            }
            is SpaceFormEvent.RemoveEquipment ->
                update { state -> state.copy(equipment = state.equipment.filterIndexed { i, _ -> i != event.index }) }
            SpaceFormEvent.Submit -> submit()
            SpaceFormEvent.SubmissionHandled -> update { it.copy(isSubmitted = false) }
            is SpaceFormEvent.EditSpace -> startEditing(event.space)
            SpaceFormEvent.CancelEdit -> {
                discardUnsavedPhoto()
                _uiState.value = initialState()
            }
            is SpaceFormEvent.AskDelete -> update { it.copy(deleting = event.space) }
            SpaceFormEvent.DismissDelete -> update { it.copy(deleting = null) }
            SpaceFormEvent.ConfirmDelete -> deleteSpace()
            SpaceFormEvent.FeedbackShown -> update { it.copy(feedback = null) }
        }
    }

    /** Carga un espacio ya registrado en el formulario para modificarlo. */
    private fun startEditing(space: Space) {
        discardUnsavedPhoto()
        _uiState.value = validate(
            SpaceFormUiState(
                registeredSpaces = _uiState.value.registeredSpaces,
                code = space.code,
                name = space.name,
                capacity = space.capacity.toString(),
                location = space.location,
                equipment = space.equipment,
                photoPath = space.photoPath,
                originalPhotoPath = space.photoPath,
                editingId = space.id
            )
        )
    }

    /** Borra del teléfono una foto recién tomada que no se guardó; la foto original del espacio se respeta. */
    private fun discardUnsavedPhoto() {
        val state = _uiState.value
        if (state.photoPath != state.originalPhotoPath) PhotoStorage.delete(state.photoPath)
    }

    private fun deleteSpace() {
        val space = _uiState.value.deleting ?: return
        viewModelScope.launch {
            when (val result = spaceRepository.deleteSpace(space.id)) {
                SpaceDeleteResult.Success -> {
                    PhotoStorage.delete(space.photoPath)
                    if (_uiState.value.editingId == space.id) _uiState.value = initialState()
                    update { it.copy(deleting = null, feedback = "Espacio eliminado.") }
                }
                // Por ejemplo: tiene clases o reservas vigentes. El servidor explica el motivo.
                is SpaceDeleteResult.Failure -> update { it.copy(deleting = null, feedback = result.message) }
            }
        }
    }

    private fun addEquipment() {
        val state = _uiState.value
        val error = SpaceValidators.validateEquipmentName(
            state.equipmentName,
            state.equipment.map { it.name }
        )
        if (error != null) {
            update { it.copy(equipmentError = error) }
            return
        }
        update {
            it.copy(
                equipment = it.equipment + Equipment(it.equipmentName.trim(), it.equipmentStatus),
                equipmentName = "",
                equipmentStatus = EquipmentStatus.AVAILABLE,
                equipmentError = null
            )
        }
    }

    private fun submit() {
        if (_uiState.value.isSubmitting) return
        update { it.copy(touched = SpaceField.entries.toSet()) }
        val state = _uiState.value
        if (!state.isFormValid) return

        val editingId = state.editingId
        viewModelScope.launch {
            update { it.copy(isSubmitting = true, submitError = null) }
            val capacity = state.capacity.trim().toInt() // ya validado
            val result = if (editingId == null) {
                spaceRepository.addSpace(
                    code = state.code,
                    name = state.name,
                    capacity = capacity,
                    location = state.location,
                    equipment = state.equipment,
                    photoPath = state.photoPath
                )
            } else {
                spaceRepository.updateSpace(
                    id = editingId,
                    code = state.code,
                    name = state.name,
                    capacity = capacity,
                    location = state.location,
                    equipment = state.equipment,
                    photoPath = state.photoPath
                )
            }
            when (result) {
                // Formulario limpio + aviso de éxito (la pantalla muestra el mensaje y baja la bandera)
                is SpaceSaveResult.Success -> {
                    if (editingId != null && state.originalPhotoPath != state.photoPath) {
                        PhotoStorage.delete(state.originalPhotoPath) // la foto anterior ya no se usa
                    }
                    val message = if (editingId == null) "Espacio registrado correctamente." else "Espacio actualizado correctamente."
                    _uiState.value = initialState().copy(isSubmitted = true, submittedMessage = message)
                }
                is SpaceSaveResult.Failure ->
                    update { it.copy(isSubmitting = false, submitError = result.message) }
            }
        }
    }

    private fun initialState() =
        validate(SpaceFormUiState(registeredSpaces = spaceRepository.spaces.value))

    private fun update(transform: (SpaceFormUiState) -> SpaceFormUiState) {
        _uiState.update { validate(transform(it)) }
    }

    private fun validate(state: SpaceFormUiState): SpaceFormUiState {
        // Al editar, el código del propio espacio no cuenta como duplicado.
        val existingCodes = state.registeredSpaces
            .filter { it.id != state.editingId }
            .map { it.code.trim().uppercase() }
            .toSet()
        val errors = buildMap {
            SpaceValidators.validateCode(state.code, existingCodes)?.let { put(SpaceField.CODE, it) }
            SpaceValidators.validateName(state.name)?.let { put(SpaceField.NAME, it) }
            SpaceValidators.validateCapacity(state.capacity)?.let { put(SpaceField.CAPACITY, it) }
            SpaceValidators.validateLocation(state.location)?.let { put(SpaceField.LOCATION, it) }
        }
        return state.copy(errors = errors)
    }
}
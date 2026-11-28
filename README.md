# reservaEspacios

Aplicación móvil Android para **reservar y administrar los espacios compartidos de un instituto** (teatro, estudio de grabación, talleres, salas comunes, etc.), conectada a **tres microservicios propios**.

Hoy la coordinación de estos espacios depende de correos, mensajes y de una sola persona. Esta app la centraliza: los usuarios consultan los espacios y solicitan reservas, y un administrador las **aprueba o rechaza**, evitando choques de horario y dejando registro de lo que ocurrió.

> Proyecto de la **Evaluación Final Transversal (DSY1105 – Desarrollo de Aplicaciones Móviles)**. App en Kotlin + Jetpack Compose; backend en Node.js + Express + SQLite.

---

## Contenido

1. [Integrantes](#1-integrantes)
2. [¿Qué hace la app?](#2-qué-hace-la-app)
3. [Reglas de negocio](#3-reglas-de-negocio)
4. [Tecnologías](#4-tecnologías)
5. [Arquitectura y código fuente](#5-arquitectura-y-código-fuente)
6. [Almacenamiento local y externo](#6-almacenamiento-local-y-externo)
7. [Endpoints](#7-endpoints)
8. [Recursos nativos](#8-recursos-nativos)
9. [POO y manejo de excepciones](#9-poo-y-manejo-de-excepciones)
10. [Cómo ejecutar el proyecto](#10-cómo-ejecutar-el-proyecto)
11. [Cuentas y datos de prueba](#11-cuentas-y-datos-de-prueba)
12. [Pruebas unitarias](#12-pruebas-unitarias)
13. [APK y App Bundle firmados](#13-apk-y-app-bundle-firmados)
14. [Evidencia de trabajo colaborativo](#14-evidencia-de-trabajo-colaborativo)
15. [Cumplimiento de la evaluación](#15-cumplimiento-de-la-evaluación)
16. [Supuestos y limitaciones](#16-supuestos-y-limitaciones)

---

## 1. Integrantes

| Integrante | Responsabilidad principal |
|---|---|
| **[Completar: nombre 1]** | Arquitectura móvil, UI en Jetpack Compose, reglas de negocio y pruebas unitarias |
| **[Completar: nombre 2]** | Microservicios Node.js/Express + SQLite, integración Retrofit/caché local, firma de release (APK/AAB) y despliegue |

- **Nombre de la app:** reservaEspacios
- **Repositorio:** [Completar: enlace a GitHub]
- **Planificación:** [Completar: enlace al tablero de Trello]

---

## 2. ¿Qué hace la app?

La app tiene **cuatro perfiles con privilegios diferenciados**. Estudiante, Docente y Administrativo se eligen al registrarse; el **Administrador** no se puede elegir al registrarse (lo crea la institución; el servidor también lo rechaza).

| Privilegio | Estudiante | Docente | Administrativo | Administrador |
|---|---|---|---|---|
| Solicitudes activas a la vez (pendientes + aprobadas futuras) | 2 | 5 | 10 | Sin límite |
| Anticipación mínima | 1 día | Mismo día | Mismo día | — |
| Anticipación máxima | 14 días | 60 días | 90 días | — |
| Duración máxima de una reserva | 2 h | 4 h | 8 h | — |
| Ver la **Agenda general** (reservas aprobadas de todos los espacios) | ❌ | ❌ | ✅ | ✅ |
| Aprobar/rechazar solicitudes y administrar espacios y horarios | ❌ | ❌ | ❌ | ✅ |

Los límites se muestran en el formulario de solicitud («Tu perfil»), el calendario deshabilita las fechas fuera del rango permitido y **el servidor vuelve a aplicarlos**, de modo que no se pueden saltar llamando a la API directamente.

### Para quien solicita (Estudiante, Docente, Administrativo)

| Pestaña | Qué permite |
|---|---|
| **Inicio** | Acceso rápido para crear una solicitud y tu actividad reciente. |
| **Solicitar** | Pedir un espacio indicando actividad, asistentes, fecha y hora de inicio y término (con calendario y reloj). Valida capacidad, fechas, horarios, **feriados**, choques con clases y los límites del perfil. |
| **Mis solicitudes** | Estado de cada solicitud (pendiente, aprobada, rechazada o cancelada) y motivo del rechazo. Cancelar con confirmación. En las aprobadas: **agregar al calendario del teléfono** y **compartir**. |
| **Feriados** | Próximos feriados de Chile (API externa). No se puede reservar en un feriado. |
| **Agenda** *(solo Administrativo)* | Reservas aprobadas de todos los espacios, agrupadas por día (solo lectura). |

### Para el Administrador

| Pestaña | Qué permite |
|---|---|
| **Solicitudes** | Revisar las pendientes y **aprobar** o **rechazar** (el rechazo exige un motivo). Ver las ya resueltas. |
| **Espacios** | **Crear, editar y eliminar** espacios (código, nombre, capacidad, ubicación), su **equipamiento** con estado y una **foto tomada con la cámara**. No se puede eliminar un espacio con clases o reservas vigentes. |
| **Horarios** | Cargar y eliminar la **planificación académica** (asignatura, docente, espacio, día, horario, estudiantes). Las clases bloquean el espacio todas las semanas. |

### Para todos

- **Registro e inicio de sesión** con validación en cada campo.
- **Recuperar contraseña** en dos pasos: se pide un código de 6 dígitos al correo y luego se elige la contraseña nueva. El código vence a los 10 minutos, es de un solo uso y se bloquea tras 5 intentos fallidos.
- **Editar perfil** (menú ⋮ de la pantalla principal): cambiar el nombre y/o la contraseña. Para cambiar la contraseña se exige la actual.
- **La sesión se conserva** al cerrar la app y se precarga el último correo usado.
- **Sincronización automática:** mientras la app está visible, cada 15 segundos se actualizan espacios, horarios y reservas desde los microservicios. Lo que hace otra persona (por ejemplo, el administrador aprueba una solicitud) aparece solo.
- **Notificaciones locales:** el solicitante recibe aviso cuando su solicitud es aprobada o rechazada; el administrador, cuántas tiene pendientes al iniciar sesión.
- **Animaciones:** transición entre pestañas, entre pasos de la recuperación de contraseña, aparición de formularios y errores, elementos de lista que se mueven al cambiar, indicador de carga en los botones y animación de bienvenida.

---

## 3. Reglas de negocio

1. **Toda solicitud requiere aprobación.** Una solicitud pendiente no bloquea el horario.
2. **Prioridad académica.** Las clases del semestre tienen preferencia: no se puede solicitar un horario ocupado por una clase ni aprobar una solicitud que choque con ella.
3. **La disponibilidad se verifica al aprobar:** dos reservas aprobadas no pueden ocupar el mismo espacio a la vez.
4. **El rechazo exige un motivo** (mínimo 10 caracteres), que el solicitante puede ver.
5. **Cancelar libera el horario.**
6. **Capacidad:** los asistentes (o estudiantes de una clase) no pueden superar la capacidad del espacio.
7. **Feriados:** no se reserva en días feriados de Chile.
8. **Límites por perfil** (sección 2), aplicados en la app y en el servidor.
9. **Integridad:** un espacio con clases o reservas vigentes no se puede eliminar; no se puede reducir su capacidad por debajo de los estudiantes de una clase que lo usa. Renombrar un espacio actualiza el nombre en sus clases y reservas (comunicación entre microservicios).
10. **Seguridad básica:** contraseñas con hash **PBKDF2 y sal aleatoria** (nunca en texto plano), comparadas en tiempo constante; el perfil Administrador no se puede autoasignar.

---

## 4. Tecnologías

| Área | Tecnología |
|---|---|
| Lenguaje (app) | Kotlin 2.2.10 |
| Interfaz | Jetpack Compose + Material 3 |
| Estado y asincronía | ViewModel, `StateFlow`, corrutinas |
| Red | Retrofit 2.11 + Gson + OkHttp |
| Persistencia local | SQLite nativo (`SQLiteOpenHelper`) y SharedPreferences |
| Recursos nativos | Cámara, notificaciones, intents del sistema (calendario y compartir) |
| Backend | Node.js 22.5+ · Express 4 · SQLite (`node:sqlite`) — 3 microservicios |
| API externa | [Nager.Date](https://date.nager.at) (feriados públicos) |
| Build | Android Gradle Plugin 9.3.0 · `minSdk` 26 · `compileSdk` 37 · `versionCode` 1 (`1.0`) |
| Pruebas | JUnit 4 · `kotlinx-coroutines-test` |

---

## 5. Arquitectura y código fuente

Patrón **MVVM** por capas. La interfaz no contiene reglas: solo muestra el estado y envía eventos.

```text
                       ┌──────── ReservaApp (Android) ────────────────────────────────┐
Pantalla (Compose) ─evento─▶ ViewModel ─▶ Repositorio (interfaz) ─▶ Remote*Repository ─┼─HTTP─▶ microservicios
        ▲                       │                                          │             │
        └────── UiState ◀───────┘                                          └─ caché SQLite
                                      validation/ (reglas puras)
```

- **Un `UiState` por pantalla**, expuesto con `StateFlow`; la pantalla es *stateless*.
- **Validaciones como funciones puras** (paquete `validation`), sin dependencias de Android.
- **Repositorios detrás de interfaces.** La app usa las implementaciones `Remote*` (hablan con los microservicios y mantienen una copia en SQLite); las versiones `Fake*` (en memoria) se usan en las pruebas.
- **`RemoteRepository`** es la clase base de los cuatro repositorios remotos: centraliza cómo se ejecuta una llamada Retrofit y cómo se traducen sus fallos a excepciones propias (sección 9).
- **`AppContainer`** crea e inyecta las dependencias una sola vez.

### Código fuente de la app móvil

```text
app/src/main/java/com/example/reservaespacios/
├── ReservaApp.kt, MainActivity.kt, AppContainer.kt
├── model/            User, Space, Equipment, Reservation, AcademicClass, Holiday y RolePolicy (privilegios por perfil)
├── data/             Interfaces de repositorio, AppException, LocalCache, SessionStore, HolidayRepository y Fake* (tests)
│   ├── remote/       Retrofit (ApiClient, ApiService, DTOs), RemoteRepository (base) y Remote*Repository
│   └── local/        SQLite: AppDatabaseHelper, repositorios Sqlite* (caché), AppPreferences, PasswordHasher
├── validation/       Validadores y reglas de negocio (funciones puras)
├── nativeres/        Notificaciones, almacenamiento de fotos, intents
├── util/             Formatos y conversiones de fecha y hora
└── ui/
    ├── AppRoot.kt    Decide qué mostrar según la sesión
    ├── auth/         Login, registro y recuperación de contraseña
    ├── profile/      Editar perfil
    ├── home/         Pantalla principal, navegación por perfil y sincronización
    ├── reservation/  Formulario de solicitud
    ├── myreservations/, review/, agenda/, holidays/
    ├── spaces/       Espacios y equipamiento (administrador)
    ├── schedule/     Planificación académica (administrador)
    └── components/   Campos con validación visual, selectores, imagen local
```

### Código fuente de los microservicios

```text
backend/
├── auth-service/          puerto 3001 · usuarios, sesión, recuperación de contraseña, perfil   (auth.db)
├── spaces-service/        puerto 3002 · espacios, equipamiento y planificación académica        (spaces.db)
└── reservations-service/  puerto 3003 · solicitudes de reserva y su ciclo de aprobación         (reservations.db)
```

Cada servicio tiene **su propia base de datos** y se comunican entre sí por HTTP:
- `reservations-service` consulta a `spaces-service` (existencia y capacidad del espacio, clases que chocan) y a `auth-service` (perfil del solicitante, para aplicar sus límites).
- `spaces-service` consulta a `reservations-service` antes de eliminar un espacio (reservas vigentes) y le avisa cuando un espacio cambia de nombre.

Si un servicio vecino no responde, el que recibe la petición continúa sin esa verificación (criterio de tolerancia a fallos).

---

## 6. Almacenamiento local y externo

| | **Externo: microservicios** | **Local: SQLite** | **Local: SharedPreferences** |
|---|---|---|---|
| **Qué guarda** | Usuarios, espacios, equipamiento, horarios y reservas | Copia de lo anterior + si una solicitud ya fue notificada | Id del usuario con sesión y último correo usado |
| **Rol** | **Fuente de verdad** | Caché de lectura | Preferencias |
| **Por qué ahí** | Los datos se comparten entre dispositivos y las reglas (límites, choques, prioridad académica) deben aplicarse en un solo lugar que el usuario no pueda alterar | La app abre y muestra lo último conocido **sin conexión**; la lista se reemplaza completa cada vez que el servidor responde | Dato mínimo y rápido de leer al arrancar |

- **Estado de notificación:** el servidor no sabe nada de las notificaciones del teléfono, por eso `status_notified` solo existe en SQLite. Cuando una sincronización detecta que una solicitud pasó a aprobada o rechazada, la marca como «por avisar».
- **Sin conexión:** se puede abrir la app, restaurar la sesión y consultar los últimos datos. Las operaciones que modifican datos (crear, aprobar, editar, eliminar) **requieren conexión** y muestran un mensaje claro; no se escriben cambios solo en el teléfono para no generar datos que difieran del servidor.
- **Nunca se guarda la contraseña** en el teléfono. La copia local del usuario no incluye contraseña.
- Las fotos de los espacios son archivos en `filesDir/space_photos`; el servidor guarda solo su ruta (ver limitaciones).

---

## 7. Endpoints

### Propios (microservicios)

Todos los errores responden `{"message": "..."}` con el código HTTP correspondiente (400, 401, 403, 404, 409). La columna **App** indica si la app los usa desde la interfaz.

**auth-service** · `http://localhost:3001`

| Método | Ruta | Descripción | App |
|---|---|---|---|
| POST | `/api/auth/login` | Inicia sesión | ✅ |
| POST | `/api/auth/register` | Registra (Estudiante, Docente o Administrativo) | ✅ |
| POST | `/api/auth/forgot-password` | Pide el código de recuperación | ✅ |
| POST | `/api/auth/reset-password` | Cambia la contraseña con el código | ✅ |
| PUT | `/api/auth/users/:id` | Edita nombre y/o contraseña (exige la actual) | ✅ |
| GET | `/api/auth/users/:id` | Obtiene un usuario (restaura la sesión) | ✅ |
| GET | `/health` | Estado del servicio | — |

**spaces-service** · `http://localhost:3002`

| Método | Ruta | Descripción | App |
|---|---|---|---|
| GET | `/api/spaces` | Lista espacios con su equipamiento | ✅ |
| GET | `/api/spaces/:id` | Obtiene un espacio | solo API |
| POST | `/api/spaces` | Crea un espacio | ✅ |
| PUT | `/api/spaces/:id` | Actualiza un espacio y su equipamiento | ✅ |
| DELETE | `/api/spaces/:id` | Elimina (409 si tiene clases o reservas vigentes) | ✅ |
| GET | `/api/schedules` | Lista las clases | ✅ |
| POST | `/api/schedules` | Crea una clase (409 si se solapa) | ✅ |
| PUT | `/api/schedules/:id` | Actualiza una clase | solo API |
| DELETE | `/api/schedules/:id` | Elimina una clase | ✅ |

**reservations-service** · `http://localhost:3003`

| Método | Ruta | Descripción | App |
|---|---|---|---|
| GET | `/api/reservations` | Lista (filtros: `requesterId`, `spaceId`, `status`, `active=true`) | ✅ |
| GET | `/api/reservations/:id` | Obtiene una solicitud | solo API |
| POST | `/api/reservations` | Crea una solicitud (aplica reglas del perfil, capacidad y prioridad académica) | ✅ |
| PUT | `/api/reservations/:id` | Edita una solicitud pendiente (solo quien la hizo) | solo API |
| DELETE | `/api/reservations/:id` | Elimina una solicitud cancelada o rechazada | solo API |
| PUT | `/api/reservations/:id/approve` | Aprueba (409 si choca con una clase u otra reserva) | ✅ |
| PUT | `/api/reservations/:id/reject` | Rechaza con motivo (mín. 10 caracteres) | ✅ |
| PUT | `/api/reservations/:id/cancel` | Cancela una solicitud o reserva | ✅ |
| PUT | `/api/reservations/by-space/:spaceId/name` | Uso interno: actualiza el nombre de un espacio renombrado | interno |

### Externos

| Método | URL | Uso |
|---|---|---|
| GET | `https://date.nager.at/api/v3/PublicHolidays/{año}/CL` | Feriados de Chile: pestaña **Feriados** y bloqueo de fechas en el formulario de solicitud |

---

## 8. Recursos nativos

| Recurso | Dónde se usa | Detalle |
|---|---|---|
| **Cámara** | Espacios → «Tomar foto» | Contrato `TakePicture` con permiso `CAMERA` pedido en tiempo de ejecución. La foto se escribe mediante un `FileProvider` y se corrige su rotación (EXIF). La cámara es opcional. |
| **Notificaciones** | Al iniciar sesión y durante la sincronización | Canal de notificación y permiso `POST_NOTIFICATIONS` (Android 13+). Avisa al solicitante de solicitudes aprobadas o rechazadas, y al administrador de las pendientes. |
| **Intents del sistema** | Mis solicitudes → reservas aprobadas | «Agregar al calendario» abre el Calendario del teléfono con el evento rellenado y «Compartir» abre el selector del sistema. No requieren permisos. |

---

## 9. POO y manejo de excepciones

**Herencia y polimorfismo**

- **`RolePolicy`** (clase sellada) con una subclase por perfil (`StudentPolicy`, `TeacherPolicy`, `StaffPolicy`, `AdminPolicy`). Cada una redefine sus límites y la app le pregunta a la política qué puede hacer el usuario, en lugar de repetir «si es estudiante… si es docente…».
- **`RemoteRepository`** (clase abstracta): base común de `RemoteAuthRepository`, `RemoteSpaceRepository`, `RemoteScheduleRepository` y `RemoteReservationRepository`.
- **Interfaces de repositorio** con varias implementaciones intercambiables (`Remote*`, `Sqlite*` como caché y `Fake*` en pruebas).

**Jerarquía de excepciones** (`data/AppException.kt`)

```text
AppException
├── NetworkException            sin conexión / servidor caído
└── ApiException(code)          el servidor respondió con un error HTTP
    ├── BadRequestException     400      ├── ForbiddenException   403
    ├── UnauthorizedException   401      ├── ConflictException    409
    └── NotFoundException       404      └── ServerException      5xx
```

Los repositorios remotos atrapan `AppException` y devuelven el mensaje del servidor al ViewModel (`ReservationActionResult.Failure`, `SpaceSaveResult.Failure`, etc.) o lo relanzan cuando la operación no tiene un resultado tipado (`submit`, `removeClass`). Los datos inesperados del servidor (un perfil o una fecha que la app no reconoce) también se convierten en una excepción controlada en lugar de cerrar la app.

---

## 10. Cómo ejecutar el proyecto

### 1) Microservicios

**Requisito:** **Node.js 22.5 o superior** (usan `node:sqlite`). Comprueba con `node -v`.

Abre **tres terminales**, una por servicio:

```bash
cd backend/auth-service          && npm install && npm start     # http://localhost:3001
cd backend/spaces-service        && npm install && npm start     # http://localhost:3002
cd backend/reservations-service  && npm install && npm start     # http://localhost:3003
```

Cada servicio crea su base de datos (`*.db`) y la llena con datos de ejemplo la primera vez. Para **empezar de cero**, detén los servicios, borra los archivos `.db` y vuelve a iniciarlos. Comprueba que estén arriba con `http://localhost:3001/health` (y `3002`, `3003`).

> **Recuperación de contraseña en modo demostración:** como no hay servidor de correo, `auth-service` devuelve el código en la respuesta y la app lo muestra en pantalla. Con `DEMO_MODE=false` no lo devuelve (en producción se enviaría por correo).

### 2) App Android

**Requisitos:** Android Studio reciente (compatible con AGP 9.3.0), **JDK 17 o superior** (usar el JetBrains Runtime `jbr` integrado en Android Studio), Android SDK 37 y un emulador o dispositivo con **Android 8.0 (API 26) o superior**.

1. Clona el repositorio y ábrelo en **Android Studio** (*File ▸ Open*). Espera a que termine la sincronización de Gradle.
2. **Con los microservicios ya corriendo**, elige un emulador o dispositivo físico y presiona **Run ▸ Run 'app'**.

También por terminal: `./gradlew installDebug` (instala) y `./gradlew testDebugUnitTest` (pruebas).

### Emulador vs. celular real

En `data/remote/ApiClient.kt` hay una sola constante, `BACKEND_HOST`:

- **Emulador de Android Studio:** `"10.0.2.2"` (es el «localhost» del computador visto desde el emulador).
- **Celular real:** la IP de tu computador en la misma red Wi-Fi (por ejemplo `"192.168.100.11"`). El computador debe permitir conexiones entrantes a los puertos 3001–3003.
- **Servicios publicados** (Render, Railway…): cambia también las URLs a `https`.

> Si ves «No hay conexión con el servidor», revisa que los tres servicios estén corriendo y que `BACKEND_HOST` sea el correcto.

---

## 11. Cuentas y datos de prueba

| Perfil | Correo | Contraseña |
|---|---|---|
| **Administrador** | `admin@instituto.cl` | `Admin1234` |
| **Docente** | `docente@instituto.cl` | `Docente123` |
| **Estudiante** | `estudiante@instituto.cl` | `Estudiante123` |
| **Administrativo** | `ana@instituto.cl` | `Admin1234` |

También puedes **registrar** cuentas nuevas desde la pantalla de registro (contraseña de al menos 8 caracteres, con letras y números).

**Datos de ejemplo:** 4 espacios (Teatro con proyector y micrófonos, Estudio de grabación, Taller de diseño y Sala común), 2 clases (*Diseño Gráfico I* los lunes en el Taller y *Producción Audiovisual* los miércoles en el Estudio) y 2 solicitudes pendientes para el Teatro **mañana** que se solapan entre sí.

### Recorrido de prueba sugerido

1. Entra como **administrador** y, en *Solicitudes*, **aprueba** «Ensayo de obra». Intenta aprobar «Charla de bienvenida»: debe fallar porque el Teatro ya está reservado a esa hora. **Recházala** (prueba un motivo corto y luego uno válido).
2. En *Espacios*: **crea** un espacio con equipamiento y foto; luego **edítalo** (lápiz) y **elimínalo** (papelera). Intenta eliminar el Teatro: el servidor explica por qué no se puede.
3. En *Horarios*, registra una clase; intenta otra que se solape (el servidor responde 409).
4. Cierra sesión y entra como **estudiante**: en *Solicitar* verás «Tu perfil: Estudiante». Pide para hoy o por más de 2 h (se rechaza), envía 2 solicitudes válidas y comprueba que la tercera se bloquea. Prueba también un día feriado.
5. **Sincronización:** con la app del estudiante abierta, aprueba su solicitud desde otro dispositivo o desde la API: el estado cambia solo y llega la notificación.
6. **Recuperar contraseña:** en el login, «¿Olvidaste tu contraseña?» → ingresa el correo → usa el código mostrado → elige la nueva clave → inicia sesión.
7. **Editar perfil:** menú ⋮ → *Editar perfil*: cambia el nombre y luego la contraseña (exige la actual).
8. Entra como **administrativo** (aparece la pestaña **Agenda**) y como **docente** (reserva el mismo día y hasta 4 h).
9. **Sin conexión:** detén los microservicios y reabre la app: se restaura la sesión y se ven los últimos datos; al intentar crear o aprobar algo, muestra el mensaje de falta de conexión.

---

## 12. Pruebas unitarias

Unas **280 pruebas unitarias** (JUnit 4 + `kotlinx-coroutines-test`) que no necesitan emulador ni red:

| Área | Qué comprueban |
|---|---|
| Validadores | Autenticación y recuperación, reservas, espacios, horarios, feriados y motivo de rechazo |
| Reglas de negocio | Privilegios por perfil (`RolePolicyRules`), cancelación, solapamiento y prioridad académica, agenda |
| Repositorios remotos | `RemoteAuth/Space/Schedule/ReservationRepository` con APIs falsas: sincronización, caché sin conexión, errores del servidor y de red |
| Excepciones | Mapeo de códigos HTTP a la jerarquía `AppException` y mensajes al usuario |
| API externa | `RemoteHolidayRepository` (éxito, errores HTTP, sin conexión, datos inválidos) |
| Repositorio en memoria | Aprobación, rechazo, cancelación y conflictos |
| Utilidades y seguridad | Fechas y horas; hash de contraseñas |
| **ViewModels** (`app/src/test/.../ui/`) | Los 12 ViewModels: cada evento, validación, éxito y fallo del repositorio, cierre de diálogos y mensajes |

### Pruebas de ViewModel y cobertura

- Una clase de prueba por ViewModel (`LoginViewModelTest`, `ReservationFormViewModelTest`, etc.). Usan dobles de repositorio en memoria (`StubRepositories.kt`) y `FakeUserPreferences`, por eso no necesitan Android ni red.
- `MainDispatcherRule` reemplaza `Dispatchers.Main` para que `viewModelScope` ejecute las corrutinas al instante.
- Los ViewModels dependen de la interfaz `UserPreferences` (la implementa `AppPreferences`), lo que permite probarlos sin `Context`.
- `DefaultConstructorsTest` crea los ViewModels por reflexión con su constructor sin argumentos (igual que `viewModel()` de Compose), inyectando repositorios de prueba en `AppContainer`.
- **Cobertura de métodos medida** (clases `*ViewModel`): entre 83 % y 100 % por clase, cerca de 90 % en total, sobre el objetivo de 80 %.
- **Medir cobertura:** en Android Studio, clic derecho sobre `app/src/test/java` → *Run 'Tests in ...' with Coverage* → en la ventana *Coverage* revisa la columna **Method, %** de las clases `*ViewModel`.

Las reglas de negocio que viven en el servidor se verificaron con un script de integración contra los tres microservicios en ejecución (CRUD completo, reglas por perfil, recuperación de contraseña y comunicación entre servicios).

---

## 13. APK y App Bundle firmados

Los artefactos de lanzamiento (`release`) se generan firmados con clave privada (Keystore `.jks`) desde Android Studio (*Build ▸ Generate Signed App Bundle / APK*) definiendo `versionCode = 1` y `versionName = "1.0"` en `app/build.gradle.kts`:

- **APK firmado (`release`):** `app/release/app-release.apk`
- **Android App Bundle firmado (`release`):** `app/release/app-release.aab`
- **Almacén de claves (Keystore):** `reservaespacios-key.jks` *(respaldado de forma segura fuera del control de versiones por seguridad)*
- **Configuración de compilación (`app/build.gradle.kts`):** variante `release` con optimización habilitada para paquetes `androidx.**`, `kotlin.**` y `kotlinx.**` junto con las reglas de conservación en `app/src/main/keepRules/rules.keep`.

---

## 14. Evidencia de trabajo colaborativo

> **[Completar]** — commits por integrante y tablero de Trello.

- **Commits por persona:** `[Completar: pegar la salida de «git shortlog -sn --all»]`
- **Tablero de Trello:** `[Completar: enlace]`

---

## 15. Cumplimiento de la evaluación

| Requisito | Estado | Dónde |
|---|---|---|
| Interfaz completa, navegación clara por perfil | ✅ | Material 3; barra inferior distinta por perfil |
| Formularios validados con íconos y mensajes visuales | ✅ | Login, registro, recuperar contraseña, editar perfil, solicitud, espacio y equipamiento, horario y motivo de rechazo |
| Validaciones desde la lógica | ✅ | Paquete `validation` (funciones puras) + `ViewModel`s |
| Animaciones funcionales | ✅ | Sección 2 |
| Estructura modular, MVVM y persistencia local | ✅ | Secciones 5 y 6 |
| Gestión de estado desacoplada | ✅ | `UiState` + `StateFlow`; repositorios detrás de interfaces |
| ≥ 4 roles con privilegios diferenciados | ✅ | `RolePolicy` (sección 2) |
| Inicio de sesión, registro, recuperación de contraseña y modificación de perfil | ✅ | `ui/auth`, `ui/profile` |
| Microservicios propios con base de datos y endpoints | ✅ | `backend/` (sección 7) |
| Integración app ↔ microservicios (CRUD desde la interfaz) | ✅ | `data/remote`; espacios con crear, editar y eliminar |
| API externa vía Retrofit mostrada en la interfaz | ✅ | Nager.Date → pestaña Feriados y formulario |
| ≥ 2 recursos nativos | ✅ | Cámara, notificaciones, intents |
| POO: clases, herencia, polimorfismo y excepciones | ✅ | Sección 9 |
| Pruebas unitarias | ✅ | Sección 12 |
| Almacenamiento local y externo diferenciados y justificados | ✅ | Sección 6 |
| APK y AAB firmados + `.jks` | ✅ | Sección 13 |
| GitHub + Trello con trabajo de ambos | ⏳ | Sección 14 |

---

## 16. Supuestos y limitaciones

- **Microservicios en Node.js (Express), no en Spring Boot.** El equipo eligió Node.js por su rapidez de desarrollo y porque SQLite viene integrado (`node:sqlite`), sin servidor de base de datos aparte. Cumple lo pedido: microservicios independientes, cada uno con su propia base de datos, CRUD completo y endpoints REST documentados (sección 7), consumidos por la app con Retrofit.
- **Sin tokens de sesión (JWT).** Los microservicios identifican al usuario por el id que envía la app, no por un token; por eso, por ejemplo, el servidor no puede verificar que quien aprueba una solicitud sea realmente administrador. Es el siguiente paso natural de seguridad.
- **Fotos:** la foto se guarda como archivo en el teléfono que la tomó y el servidor guarda solo la ruta; en otro dispositivo el espacio se ve sin foto. Compartirlas requeriría subirlas al servidor.
- **Sin conexión solo se puede consultar.** Las modificaciones requieren conexión (ver sección 6).
- **Sincronización por consulta periódica** (cada 15 s), no por conexión en tiempo real (WebSocket). Las notificaciones aparecen mientras la app está abierta; con la app cerrada no llegan.
- **Recuperación de contraseña en modo demostración:** el código se muestra en la app porque no hay servidor de correo.
- **Cancelación:** se puede cancelar una solicitud pendiente o una reserva aprobada que aún no ocurrió. El plazo mínimo está por definir con el cliente.
- **Clases del semestre:** se repiten todas las semanas, sin fecha de inicio ni de término.
- **Límites por perfil:** son valores propuestos por el equipo (definidos en `RolePolicy` y replicados en `reservations-service`); se pueden ajustar con el cliente.
- **Feriados:** si la API de feriados no responde, el formulario no bloquea esas fechas (la pestaña Feriados muestra el error con opción de reintentar).
- **Pendientes de producto:** check-in del responsable, invitados externos, estadísticas, notificaciones por correo, migraciones de base de datos local (hoy `onUpgrade` está vacío) y textos en `strings.xml`.

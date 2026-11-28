const express = require('express');
const cors = require('cors');
const { DatabaseSync } = require('node:sqlite');

const app = express();
const PORT = process.env.PORT || 3003;
const SPACES_SERVICE_URL = process.env.SPACES_SERVICE_URL || 'http://localhost:3002';
const AUTH_SERVICE_URL = process.env.AUTH_SERVICE_URL || 'http://localhost:3001';

app.use(cors());
app.use(express.json());

// Base de datos SQLite independiente para Reservas
const db = new DatabaseSync('./reservations.db');

db.exec(`
  CREATE TABLE IF NOT EXISTS reservations (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    space_id INTEGER NOT NULL,
    space_name TEXT NOT NULL,
    requester_id INTEGER NOT NULL,
    requester_name TEXT NOT NULL,
    activity TEXT NOT NULL,
    attendees INTEGER NOT NULL,
    date TEXT NOT NULL,
    start_time TEXT NOT NULL,
    end_time TEXT NOT NULL,
    status TEXT NOT NULL,
    rejection_reason TEXT
  )
`);

// ---------- Fechas (hora local del servidor) ----------

const DATE_RE = /^\d{4}-\d{2}-\d{2}$/;
const TIME_RE = /^([01]\d|2[0-3]):[0-5]\d$/;

function formatDate(d) {
  const pad = (n) => String(n).padStart(2, '0');
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`;
}

function todayStr() {
  return formatDate(new Date());
}

function addDays(dateStr, days) {
  const [y, m, d] = dateStr.split('-').map(Number);
  return formatDate(new Date(y, m - 1, d + days));
}

function isRealDate(value) {
  if (typeof value !== 'string' || !DATE_RE.test(value)) return false;
  const [y, m, d] = value.split('-').map(Number);
  const date = new Date(y, m - 1, d);
  return date.getFullYear() === y && date.getMonth() === m - 1 && date.getDate() === d;
}

/** Día ISO: 1 = lunes ... 7 = domingo (igual que java.time.DayOfWeek). */
function isoDayOf(dateStr) {
  const [y, m, d] = dateStr.split('-').map(Number);
  const day = new Date(y, m - 1, d).getDay();
  return day === 0 ? 7 : day;
}

function toMinutes(time) {
  const [h, m] = time.split(':').map(Number);
  return h * 60 + m;
}

// Datos iniciales (Seed)
const countRes = db.prepare('SELECT COUNT(*) as total FROM reservations').get().total;
if (countRes === 0) {
  const tomorrow = addDays(todayStr(), 1);
  const insertRes = db.prepare(`
    INSERT INTO reservations (space_id, space_name, requester_id, requester_name, activity, attendees, date, start_time, end_time, status)
    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 'PENDING')
  `);
  insertRes.run(1, 'Teatro', 2, 'Docente de prueba', 'Ensayo de obra', 30, tomorrow, '10:00', '12:00');
  insertRes.run(1, 'Teatro', 4, 'Ana Pérez (Administrativo)', 'Charla de bienvenida', 80, tomorrow, '11:00', '13:00');
}

function mapReservation(r) {
  return {
    id: r.id,
    spaceId: r.space_id,
    spaceName: r.space_name,
    requesterId: r.requester_id,
    requesterName: r.requester_name,
    activity: r.activity,
    attendees: r.attendees,
    date: r.date,
    startTime: r.start_time,
    endTime: r.end_time,
    status: r.status,
    rejectionReason: r.rejection_reason || null
  };
}

// ---------- Comunicación con otros microservicios ----------

/** GET a otro servicio. Devuelve { status, ok, data } o null si no responde. */
async function fetchJson(url) {
  try {
    const resp = await fetch(url, { signal: AbortSignal.timeout(3000) });
    const data = resp.ok ? await resp.json() : null;
    return { status: resp.status, ok: resp.ok, data };
  } catch (_err) {
    return null;
  }
}

/** Prioridad académica: devuelve la clase que choca con ese horario, o undefined. */
async function findClassConflict(spaceId, date, start, end) {
  const result = await fetchJson(`${SPACES_SERVICE_URL}/api/schedules`);
  if (!result || !result.ok) return undefined; // si spaces-service no responde, se sigue (criterio original)
  const day = isoDayOf(date);
  return result.data.find(
    (c) => c.spaceId === spaceId && c.dayOfWeek === day && start < c.endTime && c.startTime < end
  );
}

// ---------- Privilegios por perfil (los mismos que RolePolicy en la app) ----------

const POLICIES = {
  STUDENT: { label: 'Estudiante', canRequest: true, maxActive: 2, minAdvanceDays: 1, maxAdvanceDays: 14, maxDurationMin: 120 },
  TEACHER: { label: 'Docente', canRequest: true, maxActive: 5, minAdvanceDays: 0, maxAdvanceDays: 60, maxDurationMin: 240 },
  STAFF: { label: 'Administrativo', canRequest: true, maxActive: 10, minAdvanceDays: 0, maxAdvanceDays: 90, maxDurationMin: 480 },
  ADMIN: { label: 'Administrador', canRequest: false, maxActive: null, minAdvanceDays: 0, maxAdvanceDays: null, maxDurationMin: null }
};

function hours(minutes) {
  const h = Math.floor(minutes / 60);
  const m = minutes % 60;
  return m === 0 ? `${h} h` : `${h} h ${m} min`;
}

/** Devuelve el mensaje de error si la solicitud incumple el perfil, o null. */
function checkPolicy(profile, { date, start, end, requesterId, excludeId }) {
  const policy = POLICIES[profile];
  if (!policy) return null;
  if (!policy.canRequest) return `Un ${policy.label} no solicita espacios: los gestiona`;

  const today = todayStr();
  if (date < addDays(today, policy.minAdvanceDays)) {
    return `Como ${policy.label} debes solicitar con al menos ${policy.minAdvanceDays} día(s) de anticipación`;
  }
  if (policy.maxAdvanceDays !== null && date > addDays(today, policy.maxAdvanceDays)) {
    return `Como ${policy.label} puedes reservar hasta ${policy.maxAdvanceDays} días antes`;
  }
  if (policy.maxDurationMin !== null && toMinutes(end) - toMinutes(start) > policy.maxDurationMin) {
    return `Como ${policy.label} puedes reservar hasta ${hours(policy.maxDurationMin)}`;
  }
  if (policy.maxActive !== null) {
    const active = db.prepare(`
      SELECT COUNT(*) AS n FROM reservations
      WHERE requester_id = ? AND status IN ('PENDING', 'APPROVED') AND date >= ? AND id != ?
    `).get(requesterId, today, excludeId).n;
    if (active >= policy.maxActive) {
      return `Ya tienes ${active} solicitudes activas (máximo para ${policy.label}: ${policy.maxActive})`;
    }
  }
  return null;
}

/**
 * Valida una solicitud (alta o edición). Devuelve { status, message } si hay error,
 * o { value } con los datos normalizados.
 */
async function validateReservation(body, excludeId = 0) {
  const { spaceId, requesterId, date, startTime, endTime } = body;
  const activity = String(body.activity ?? '').trim();
  const attendees = Number(body.attendees);

  if (!Number.isInteger(Number(spaceId)) || !Number.isInteger(Number(requesterId))) {
    return { status: 400, message: 'Espacio y solicitante son obligatorios' };
  }
  if (activity.length < 5 || activity.length > 100) {
    return { status: 400, message: 'La actividad debe tener entre 5 y 100 caracteres' };
  }
  if (!Number.isInteger(attendees) || attendees < 1) {
    return { status: 400, message: 'Debe haber al menos 1 asistente' };
  }
  if (!isRealDate(date)) return { status: 400, message: 'La fecha debe tener el formato AAAA-MM-DD' };
  if (date < todayStr()) return { status: 400, message: 'La fecha no puede ser pasada' };
  if (typeof startTime !== 'string' || !TIME_RE.test(startTime) || typeof endTime !== 'string' || !TIME_RE.test(endTime)) {
    return { status: 400, message: 'Las horas deben tener el formato HH:MM' };
  }
  if (startTime >= endTime) {
    return { status: 400, message: 'La hora de término debe ser posterior a la de inicio' };
  }

  let spaceName = String(body.spaceName ?? '').trim();
  let requesterName = String(body.requesterName ?? '').trim();

  // Espacio: debe existir y tener capacidad suficiente (si spaces-service responde).
  const space = await fetchJson(`${SPACES_SERVICE_URL}/api/spaces/${Number(spaceId)}`);
  if (space && space.status === 404) return { status: 404, message: 'El espacio no existe' };
  if (space && space.ok) {
    spaceName = space.data.name;
    if (attendees > space.data.capacity) {
      return { status: 400, message: `Los asistentes superan la capacidad de ${space.data.name} (${space.data.capacity})` };
    }
  }

  // Solicitante: debe existir y cumplir los límites de su perfil (si auth-service responde).
  const user = await fetchJson(`${AUTH_SERVICE_URL}/api/auth/users/${Number(requesterId)}`);
  if (user && user.status === 404) return { status: 404, message: 'El solicitante no existe' };
  if (user && user.ok) {
    requesterName = user.data.name;
    const policyError = checkPolicy(user.data.profile, {
      date, start: startTime, end: endTime, requesterId: Number(requesterId), excludeId
    });
    if (policyError) return { status: 403, message: policyError };
  }
  if (!spaceName || !requesterName) {
    return { status: 400, message: 'Faltan el nombre del espacio y del solicitante' };
  }

  // Prioridad académica: no se solicita un horario ocupado por una clase.
  const classConflict = await findClassConflict(Number(spaceId), date, startTime, endTime);
  if (classConflict) {
    return {
      status: 409,
      message: `Choca con la clase ${classConflict.subject} (${classConflict.startTime}-${classConflict.endTime})`
    };
  }

  return {
    value: {
      spaceId: Number(spaceId), spaceName, requesterId: Number(requesterId), requesterName,
      activity, attendees, date, startTime, endTime
    }
  };
}

app.get('/health', (_req, res) => res.json({ service: 'reservations-service', status: 'OK' }));

// 1. Listar reservas (filtros opcionales: requesterId, spaceId, status, active=true)
app.get('/api/reservations', (req, res) => {
  const where = [];
  const params = [];
  if (req.query.requesterId) { where.push('requester_id = ?'); params.push(Number(req.query.requesterId)); }
  if (req.query.spaceId) { where.push('space_id = ?'); params.push(Number(req.query.spaceId)); }
  if (req.query.status) { where.push('status = ?'); params.push(String(req.query.status)); }
  if (req.query.active === 'true') {
    where.push("status IN ('PENDING', 'APPROVED') AND date >= ?");
    params.push(todayStr());
  }
  const sql = `SELECT * FROM reservations ${where.length ? 'WHERE ' + where.join(' AND ') : ''} ORDER BY id`;
  res.json(db.prepare(sql).all(...params).map(mapReservation));
});

// 2. Obtener una reserva
app.get('/api/reservations/:id', (req, res) => {
  const row = db.prepare('SELECT * FROM reservations WHERE id = ?').get(Number(req.params.id));
  if (!row) return res.status(404).json({ message: 'La solicitud no existe' });
  res.json(mapReservation(row));
});

// 3. Crear nueva solicitud de reserva
app.post('/api/reservations', async (req, res) => {
  const { status, message, value } = await validateReservation(req.body);
  if (message) return res.status(status).json({ message });

  const info = db.prepare(`
    INSERT INTO reservations (space_id, space_name, requester_id, requester_name, activity, attendees, date, start_time, end_time, status)
    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 'PENDING')
  `).run(
    value.spaceId, value.spaceName, value.requesterId, value.requesterName,
    value.activity, value.attendees, value.date, value.startTime, value.endTime
  );

  const created = db.prepare('SELECT * FROM reservations WHERE id = ?').get(Number(info.lastInsertRowid));
  res.status(201).json(mapReservation(created));
});

// 4. Editar una solicitud (solo si sigue pendiente y solo quien la hizo)
app.put('/api/reservations/:id', async (req, res) => {
  const id = Number(req.params.id);
  const target = db.prepare('SELECT * FROM reservations WHERE id = ?').get(id);
  if (!target) return res.status(404).json({ message: 'La solicitud no existe' });
  if (target.status !== 'PENDING') {
    return res.status(409).json({ message: 'Solo se pueden editar solicitudes pendientes' });
  }
  if (Number(req.body.requesterId) !== target.requester_id) {
    return res.status(403).json({ message: 'Solo quien hizo la solicitud puede editarla' });
  }

  const { status, message, value } = await validateReservation(req.body, id);
  if (message) return res.status(status).json({ message });

  db.prepare(`
    UPDATE reservations
    SET space_id = ?, space_name = ?, activity = ?, attendees = ?, date = ?, start_time = ?, end_time = ?
    WHERE id = ?
  `).run(value.spaceId, value.spaceName, value.activity, value.attendees, value.date, value.startTime, value.endTime, id);

  res.json(mapReservation(db.prepare('SELECT * FROM reservations WHERE id = ?').get(id)));
});

// 5. Eliminar del historial (solo solicitudes ya canceladas o rechazadas)
app.delete('/api/reservations/:id', (req, res) => {
  const id = Number(req.params.id);
  const target = db.prepare('SELECT * FROM reservations WHERE id = ?').get(id);
  if (!target) return res.status(404).json({ message: 'La solicitud no existe' });
  if (target.status !== 'CANCELLED' && target.status !== 'REJECTED') {
    return res.status(409).json({ message: 'Solo se pueden eliminar solicitudes canceladas o rechazadas' });
  }
  db.prepare('DELETE FROM reservations WHERE id = ?').run(id);
  res.status(204).send();
});

// 6. Aprobar solicitud (con comunicación entre microservicios para prioridad académica)
app.put('/api/reservations/:id/approve', async (req, res) => {
  const id = Number(req.params.id);
  const target = db.prepare('SELECT * FROM reservations WHERE id = ?').get(id);

  if (!target) return res.status(404).json({ message: 'La solicitud ya no existe' });
  if (target.status !== 'PENDING') return res.status(400).json({ message: 'Esta solicitud ya fue resuelta' });

  const classConflict = await findClassConflict(target.space_id, target.date, target.start_time, target.end_time);
  if (classConflict) {
    return res.status(409).json({
      message: `No se puede aprobar: choca con la clase ${classConflict.subject} (${classConflict.startTime}-${classConflict.endTime})`
    });
  }

  // Verificar choque con otras reservas ya aprobadas
  const conflict = db.prepare(`
    SELECT * FROM reservations
    WHERE id != ? AND status = 'APPROVED' AND space_id = ? AND date = ?
      AND ? < end_time AND start_time < ?
  `).get(id, target.space_id, target.date, target.start_time, target.end_time);

  if (conflict) {
    return res.status(409).json({
      message: `No se puede aprobar: ${conflict.space_name} ya está reservado de ${conflict.start_time} a ${conflict.end_time}`
    });
  }

  db.prepare("UPDATE reservations SET status = 'APPROVED', rejection_reason = NULL WHERE id = ?").run(id);
  res.json({ message: 'Reserva aprobada' });
});

// 7. Rechazar solicitud
app.put('/api/reservations/:id/reject', (req, res) => {
  const id = Number(req.params.id);
  const reason = String(req.body.reason ?? '').trim();
  const target = db.prepare('SELECT * FROM reservations WHERE id = ?').get(id);

  if (!target) return res.status(404).json({ message: 'La solicitud ya no existe' });
  if (target.status !== 'PENDING') return res.status(400).json({ message: 'Esta solicitud ya fue resuelta' });
  if (reason.length < 10) {
    return res.status(400).json({ message: 'El motivo del rechazo debe tener al menos 10 caracteres' });
  }

  db.prepare("UPDATE reservations SET status = 'REJECTED', rejection_reason = ? WHERE id = ?").run(reason, id);
  res.json({ message: 'Reserva rechazada' });
});

// 8. Cancelar solicitud o reserva
app.put('/api/reservations/:id/cancel', (req, res) => {
  const id = Number(req.params.id);
  const target = db.prepare('SELECT * FROM reservations WHERE id = ?').get(id);

  if (!target) return res.status(404).json({ message: 'La solicitud ya no existe' });
  if (target.status !== 'PENDING' && target.status !== 'APPROVED') {
    return res.status(400).json({ message: 'Esta solicitud ya no se puede cancelar' });
  }

  db.prepare("UPDATE reservations SET status = 'CANCELLED' WHERE id = ?").run(id);
  res.json({ message: 'Reserva cancelada' });
});

// 9. Uso interno (lo llama spaces-service): mantiene al día el nombre de un espacio renombrado
app.put('/api/reservations/by-space/:spaceId/name', (req, res) => {
  const spaceName = String(req.body.spaceName ?? '').trim();
  if (!spaceName) return res.status(400).json({ message: 'El nombre del espacio es obligatorio' });
  db.prepare('UPDATE reservations SET space_name = ? WHERE space_id = ?').run(spaceName, Number(req.params.spaceId));
  res.json({ message: 'Nombre actualizado' });
});

app.listen(PORT, () => {
  console.log(`[reservations-service] corriendo en http://localhost:${PORT}`);
});

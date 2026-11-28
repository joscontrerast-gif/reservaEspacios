const express = require('express');
const cors = require('cors');
const { DatabaseSync } = require('node:sqlite');

const app = express();
const PORT = process.env.PORT || 3002;
const RESERVATIONS_SERVICE_URL = process.env.RESERVATIONS_SERVICE_URL || 'http://localhost:3003';

app.use(cors());
app.use(express.json());

// Base de datos SQLite independiente para Espacios y Horarios
const db = new DatabaseSync('./spaces.db');
db.exec('PRAGMA foreign_keys = ON');

db.exec(`
  CREATE TABLE IF NOT EXISTS spaces (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    code TEXT NOT NULL UNIQUE,
    name TEXT NOT NULL,
    capacity INTEGER NOT NULL,
    location TEXT NOT NULL DEFAULT '',
    photo_path TEXT
  );

  CREATE TABLE IF NOT EXISTS equipment (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    space_id INTEGER NOT NULL REFERENCES spaces(id) ON DELETE CASCADE,
    name TEXT NOT NULL,
    status TEXT NOT NULL
  );

  CREATE TABLE IF NOT EXISTS academic_classes (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    subject TEXT NOT NULL,
    teacher TEXT NOT NULL,
    space_id INTEGER NOT NULL,
    space_name TEXT NOT NULL,
    day_of_week INTEGER NOT NULL,
    start_time TEXT NOT NULL,
    end_time TEXT NOT NULL,
    students INTEGER NOT NULL
  );
`);

// Seed inicial
const countSpaces = db.prepare('SELECT COUNT(*) as total FROM spaces').get().total;
if (countSpaces === 0) {
  const insertSpace = db.prepare(
    'INSERT INTO spaces (code, name, capacity, location) VALUES (?, ?, ?, ?)'
  );
  const teatroId = Number(insertSpace.run('TEA-01', 'Teatro', 120, 'Edificio principal').lastInsertRowid);
  insertSpace.run('EST-01', 'Estudio de grabación', 15, 'Piso 2');
  insertSpace.run('TAL-01', 'Taller de diseño', 30, 'Pabellón B');
  insertSpace.run('SAL-01', 'Sala común', 40, 'Piso 1');

  const insertEq = db.prepare('INSERT INTO equipment (space_id, name, status) VALUES (?, ?, ?)');
  insertEq.run(teatroId, 'Proyector', 'AVAILABLE');
  insertEq.run(teatroId, 'Micrófonos', 'AVAILABLE');

  const insertClass = db.prepare(`
    INSERT INTO academic_classes (subject, teacher, space_id, space_name, day_of_week, start_time, end_time, students)
    VALUES (?, ?, ?, ?, ?, ?, ?, ?)
  `);
  insertClass.run('Diseño Gráfico I', 'Prof. Rojas', 3, 'Taller de diseño', 1, '08:30', '10:00', 25);
  insertClass.run('Producción Audiovisual', 'Prof. Soto', 2, 'Estudio de grabación', 3, '14:00', '16:00', 12);
}

// ---------- Validaciones (las mismas reglas que los validadores de la app) ----------

const EQUIPMENT_STATUS = ['AVAILABLE', 'OUT_OF_SERVICE', 'MAINTENANCE'];
const CODE_RE = /^[A-Za-z0-9-]{2,10}$/;
const TIME_RE = /^([01]\d|2[0-3]):[0-5]\d$/;

function isIntInRange(value, min, max) {
  return Number.isInteger(Number(value)) && Number(value) >= min && Number(value) <= max;
}

/** Valida y normaliza el cuerpo de un espacio. Devuelve { error } o { value }. */
function parseSpaceBody(body) {
  const code = String(body.code ?? '').trim().toUpperCase();
  const name = String(body.name ?? '').trim();
  const location = String(body.location ?? '').trim();
  const equipment = body.equipment ?? [];
  const photoPath = body.photoPath ?? null;

  if (!code || !name || body.capacity === undefined || body.capacity === null || body.capacity === '') {
    return { error: 'Código, nombre y capacidad son obligatorios' };
  }
  if (!CODE_RE.test(code)) return { error: 'El código debe tener de 2 a 10 letras, números o guiones' };
  if (name.length < 3 || name.length > 50) return { error: 'El nombre debe tener entre 3 y 50 caracteres' };
  if (!isIntInRange(body.capacity, 1, 1000)) return { error: 'La capacidad debe ser un entero entre 1 y 1000' };
  if (location.length > 60) return { error: 'La ubicación admite como máximo 60 caracteres' };
  if (!Array.isArray(equipment)) return { error: 'El equipamiento debe ser una lista' };

  const seen = new Set();
  const cleanEquipment = [];
  for (const item of equipment) {
    const eqName = String(item?.name ?? '').trim();
    const status = item?.status ?? 'AVAILABLE';
    if (eqName.length < 2 || eqName.length > 40) {
      return { error: 'Cada equipo debe tener un nombre de 2 a 40 caracteres' };
    }
    if (!EQUIPMENT_STATUS.includes(status)) return { error: `Estado de equipo inválido: ${status}` };
    if (seen.has(eqName.toLowerCase())) return { error: `El equipo "${eqName}" está repetido` };
    seen.add(eqName.toLowerCase());
    cleanEquipment.push({ name: eqName, status });
  }

  return {
    value: { code, name, capacity: Number(body.capacity), location, equipment: cleanEquipment, photoPath }
  };
}

function toTime(value) {
  return typeof value === 'string' && TIME_RE.test(value) ? value : null;
}

// ---------- Mapeo ----------

function mapSpace(row, equipmentRows) {
  return {
    id: row.id,
    name: row.name,
    capacity: row.capacity,
    code: row.code,
    location: row.location,
    photoPath: row.photo_path || null,
    equipment: equipmentRows
      .filter((e) => e.space_id === row.id)
      .map((e) => ({ name: e.name, status: e.status }))
  };
}

function getSpace(id) {
  const row = db.prepare('SELECT * FROM spaces WHERE id = ?').get(id);
  if (!row) return null;
  const equipmentRows = db.prepare('SELECT space_id, name, status FROM equipment WHERE space_id = ? ORDER BY id').all(id);
  return mapSpace(row, equipmentRows);
}

function mapClass(r) {
  return {
    id: r.id,
    subject: r.subject,
    teacher: r.teacher,
    spaceId: r.space_id,
    spaceName: r.space_name,
    dayOfWeek: r.day_of_week,
    startTime: r.start_time,
    endTime: r.end_time,
    students: r.students
  };
}

function transaction(work) {
  db.exec('BEGIN');
  try {
    const result = work();
    db.exec('COMMIT');
    return result;
  } catch (err) {
    db.exec('ROLLBACK');
    throw err;
  }
}

app.get('/health', (_req, res) => res.json({ service: 'spaces-service', status: 'OK' }));

// --- ENDPOINTS DE ESPACIOS ---

app.get('/api/spaces', (_req, res) => {
  const spaces = db.prepare('SELECT * FROM spaces ORDER BY id').all();
  const equipmentRows = db.prepare('SELECT space_id, name, status FROM equipment ORDER BY id').all();
  res.json(spaces.map((s) => mapSpace(s, equipmentRows)));
});

app.get('/api/spaces/:id', (req, res) => {
  const space = getSpace(Number(req.params.id));
  if (!space) return res.status(404).json({ message: 'El espacio no existe' });
  res.json(space);
});

app.post('/api/spaces', (req, res) => {
  const { error, value } = parseSpaceBody(req.body);
  if (error) return res.status(400).json({ message: error });

  const exists = db.prepare('SELECT id FROM spaces WHERE UPPER(code) = ?').get(value.code);
  if (exists) {
    return res.status(409).json({ message: 'Ya existe un espacio con ese código' });
  }

  const newId = transaction(() => {
    const info = db.prepare(
      'INSERT INTO spaces (code, name, capacity, location, photo_path) VALUES (?, ?, ?, ?, ?)'
    ).run(value.code, value.name, value.capacity, value.location, value.photoPath);
    const id = Number(info.lastInsertRowid);
    const insertEq = db.prepare('INSERT INTO equipment (space_id, name, status) VALUES (?, ?, ?)');
    value.equipment.forEach((eq) => insertEq.run(id, eq.name, eq.status));
    return id;
  });

  res.status(201).json(getSpace(newId));
});

app.put('/api/spaces/:id', async (req, res) => {
  const id = Number(req.params.id);
  const current = getSpace(id);
  if (!current) return res.status(404).json({ message: 'El espacio no existe' });

  const { error, value } = parseSpaceBody(req.body);
  if (error) return res.status(400).json({ message: error });

  const duplicate = db.prepare('SELECT id FROM spaces WHERE UPPER(code) = ? AND id != ?').get(value.code, id);
  if (duplicate) {
    return res.status(409).json({ message: 'Ya existe un espacio con ese código' });
  }
  // No se puede dejar un espacio más chico que una clase que ya lo usa.
  const tooBig = db.prepare(
    'SELECT subject, students FROM academic_classes WHERE space_id = ? AND students > ? LIMIT 1'
  ).get(id, value.capacity);
  if (tooBig) {
    return res.status(409).json({
      message: `La clase ${tooBig.subject} tiene ${tooBig.students} estudiantes: la capacidad no puede ser menor`
    });
  }

  transaction(() => {
    db.prepare(
      'UPDATE spaces SET code = ?, name = ?, capacity = ?, location = ?, photo_path = ? WHERE id = ?'
    ).run(value.code, value.name, value.capacity, value.location, value.photoPath, id);
    db.prepare('DELETE FROM equipment WHERE space_id = ?').run(id);
    const insertEq = db.prepare('INSERT INTO equipment (space_id, name, status) VALUES (?, ?, ?)');
    value.equipment.forEach((eq) => insertEq.run(id, eq.name, eq.status));
    // space_name está duplicado en las clases: se mantiene al día.
    db.prepare('UPDATE academic_classes SET space_name = ? WHERE space_id = ?').run(value.name, id);
  });

  // Comunicación entre microservicios: reservas-service también guarda el nombre del espacio.
  if (current.name !== value.name) {
    try {
      await fetch(`${RESERVATIONS_SERVICE_URL}/api/reservations/by-space/${id}/name`, {
        method: 'PUT',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ spaceName: value.name })
      });
    } catch (_err) {
      // Si reservations-service no responde, el nombre se corrige la próxima vez que se edite.
    }
  }

  res.json(getSpace(id));
});

app.delete('/api/spaces/:id', async (req, res) => {
  const id = Number(req.params.id);
  if (!getSpace(id)) return res.status(404).json({ message: 'El espacio no existe' });

  const classes = db.prepare('SELECT COUNT(*) AS n FROM academic_classes WHERE space_id = ?').get(id).n;
  if (classes > 0) {
    return res.status(409).json({
      message: `No se puede eliminar: tiene ${classes} clase(s) en la planificación académica`
    });
  }

  // Comunicación entre microservicios: no se elimina un espacio con reservas vigentes.
  try {
    const resp = await fetch(`${RESERVATIONS_SERVICE_URL}/api/reservations?spaceId=${id}&active=true`);
    if (resp.ok) {
      const active = await resp.json();
      if (active.length > 0) {
        return res.status(409).json({
          message: `No se puede eliminar: tiene ${active.length} reserva(s) vigente(s). Cancélalas primero`
        });
      }
    }
  } catch (_err) {
    // Si reservations-service no responde, se continúa (mismo criterio que la aprobación).
  }

  db.prepare('DELETE FROM spaces WHERE id = ?').run(id); // los equipos se borran en cascada
  res.status(204).send();
});

// --- ENDPOINTS DE HORARIOS ACADÉMICOS ---

/** Valida y normaliza una clase. Devuelve { error } o { value }. */
function parseClassBody(body) {
  const subject = String(body.subject ?? '').trim();
  const teacher = String(body.teacher ?? '').trim();
  const startTime = toTime(body.startTime);
  const endTime = toTime(body.endTime);

  if (subject.length < 3 || subject.length > 60) return { error: 'La asignatura debe tener entre 3 y 60 caracteres' };
  if (teacher.length < 3 || teacher.length > 60) return { error: 'El docente debe tener entre 3 y 60 caracteres' };
  if (!isIntInRange(body.dayOfWeek, 1, 7)) return { error: 'El día debe ser un número de 1 (lunes) a 7 (domingo)' };
  if (!startTime || !endTime) return { error: 'Las horas deben tener el formato HH:MM' };
  if (startTime >= endTime) return { error: 'La hora de término debe ser posterior a la de inicio' };
  if (!isIntInRange(body.students, 1, 100000)) return { error: 'La cantidad de estudiantes debe ser al menos 1' };

  const space = getSpace(Number(body.spaceId));
  if (!space) return { error: 'El espacio indicado no existe' };
  if (Number(body.students) > space.capacity) {
    return { error: `Los estudiantes superan la capacidad de ${space.name} (${space.capacity})` };
  }

  return {
    value: {
      subject, teacher, space, startTime, endTime,
      dayOfWeek: Number(body.dayOfWeek), students: Number(body.students)
    }
  };
}

function findOverlap(spaceId, day, start, end, excludeId = 0) {
  return db.prepare('SELECT * FROM academic_classes WHERE space_id = ? AND day_of_week = ? AND id != ?')
    .all(spaceId, day, excludeId)
    .find((c) => start < c.end_time && c.start_time < end);
}

function overlapMessage(spaceName, overlap) {
  return `${spaceName} ya tiene la clase ${overlap.subject} (${overlap.start_time}-${overlap.end_time}) en ese horario`;
}

app.get('/api/schedules', (_req, res) => {
  res.json(db.prepare('SELECT * FROM academic_classes ORDER BY id').all().map(mapClass));
});

app.post('/api/schedules', (req, res) => {
  const { error, value } = parseClassBody(req.body);
  if (error) return res.status(400).json({ message: error });

  const overlap = findOverlap(value.space.id, value.dayOfWeek, value.startTime, value.endTime);
  if (overlap) return res.status(409).json({ message: overlapMessage(value.space.name, overlap) });

  const info = db.prepare(`
    INSERT INTO academic_classes (subject, teacher, space_id, space_name, day_of_week, start_time, end_time, students)
    VALUES (?, ?, ?, ?, ?, ?, ?, ?)
  `).run(value.subject, value.teacher, value.space.id, value.space.name,
    value.dayOfWeek, value.startTime, value.endTime, value.students);

  const created = db.prepare('SELECT * FROM academic_classes WHERE id = ?').get(Number(info.lastInsertRowid));
  res.status(201).json(mapClass(created));
});

app.put('/api/schedules/:id', (req, res) => {
  const id = Number(req.params.id);
  if (!db.prepare('SELECT id FROM academic_classes WHERE id = ?').get(id)) {
    return res.status(404).json({ message: 'La clase no existe' });
  }

  const { error, value } = parseClassBody(req.body);
  if (error) return res.status(400).json({ message: error });

  const overlap = findOverlap(value.space.id, value.dayOfWeek, value.startTime, value.endTime, id);
  if (overlap) return res.status(409).json({ message: overlapMessage(value.space.name, overlap) });

  db.prepare(`
    UPDATE academic_classes
    SET subject = ?, teacher = ?, space_id = ?, space_name = ?, day_of_week = ?, start_time = ?, end_time = ?, students = ?
    WHERE id = ?
  `).run(value.subject, value.teacher, value.space.id, value.space.name,
    value.dayOfWeek, value.startTime, value.endTime, value.students, id);

  res.json(mapClass(db.prepare('SELECT * FROM academic_classes WHERE id = ?').get(id)));
});

app.delete('/api/schedules/:id', (req, res) => {
  const id = Number(req.params.id);
  if (!db.prepare('SELECT id FROM academic_classes WHERE id = ?').get(id)) {
    return res.status(404).json({ message: 'La clase no existe' });
  }
  db.prepare('DELETE FROM academic_classes WHERE id = ?').run(id);
  res.status(204).send();
});

app.listen(PORT, () => {
  console.log(`[spaces-service] corriendo en http://localhost:${PORT}`);
});

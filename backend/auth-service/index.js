const express = require('express');
const cors = require('cors');
const crypto = require('crypto');
const { DatabaseSync } = require('node:sqlite');

const app = express();
const PORT = process.env.PORT || 3001;

// Modo demo: no hay servidor de correo, así que el código de recuperación se devuelve en la
// respuesta (campo devCode). En producción: DEMO_MODE=false y enviarlo por correo.
const DEMO_MODE = process.env.DEMO_MODE !== 'false';
const RESET_TTL_MS = 10 * 60 * 1000; // el código vence a los 10 minutos
const RESET_MAX_ATTEMPTS = 5;
// El administrador lo crea la institución: nadie puede autoasignárselo desde la API.
const SELF_REGISTRABLE = ['STUDENT', 'TEACHER', 'STAFF'];

app.use(cors());
app.use(express.json());

// Base de datos SQLite independiente para Auth
const db = new DatabaseSync('./auth.db');

db.exec(`
  CREATE TABLE IF NOT EXISTS users (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    name TEXT NOT NULL,
    email TEXT NOT NULL UNIQUE COLLATE NOCASE,
    password_hash TEXT NOT NULL,
    salt TEXT NOT NULL,
    profile TEXT NOT NULL
  );

  CREATE TABLE IF NOT EXISTS password_resets (
    email TEXT PRIMARY KEY COLLATE NOCASE,
    code_hash TEXT NOT NULL,
    salt TEXT NOT NULL,
    expires_at INTEGER NOT NULL,
    attempts INTEGER NOT NULL DEFAULT 0
  );
`);

// ---------- Utilidades ----------

function hashPassword(password, salt) {
  return crypto.pbkdf2Sync(password, salt, 10000, 32, 'sha256').toString('hex');
}

/** Comparación en tiempo constante (evita ataques por tiempo de respuesta). */
function safeEqual(a, b) {
  const bufA = Buffer.from(String(a));
  const bufB = Buffer.from(String(b));
  return bufA.length === bufB.length && crypto.timingSafeEqual(bufA, bufB);
}

function createUser(name, email, password, profile) {
  const salt = crypto.randomBytes(16).toString('hex');
  const hash = hashPassword(password, salt);
  const stmt = db.prepare(
    'INSERT INTO users (name, email, password_hash, salt, profile) VALUES (?, ?, ?, ?, ?)'
  );
  return stmt.run(name.trim(), email.trim(), hash, salt, profile);
}

function publicUser(user, overrides = {}) {
  return { id: user.id, name: user.name, email: user.email, password: '', profile: user.profile, ...overrides };
}

// ---------- Validaciones (las mismas reglas que AuthValidators en la app) ----------

const EMAIL_RE = /^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}$/;

function validateName(value) {
  const text = String(value ?? '').trim();
  if (text.length < 3) return 'El nombre debe tener al menos 3 caracteres';
  if (text.length > 60) return 'El nombre admite como máximo 60 caracteres';
  return null;
}

function validateEmail(value) {
  const text = String(value ?? '').trim();
  if (!text) return 'Ingresa tu correo';
  if (!EMAIL_RE.test(text)) return 'Correo inválido';
  return null;
}

function validatePassword(value) {
  const text = typeof value === 'string' ? value : '';
  if (text.length < 8) return 'La contraseña debe tener al menos 8 caracteres';
  if (!/\p{L}/u.test(text)) return 'La contraseña debe incluir al menos una letra';
  if (!/\d/.test(text)) return 'La contraseña debe incluir al menos un número';
  return null;
}

// Datos iniciales (Seed) idénticos a la app Android
const countUsers = db.prepare('SELECT COUNT(*) as total FROM users').get().total;
if (countUsers === 0) {
  createUser('Coordinador de espacios', 'admin@instituto.cl', 'Admin1234', 'ADMIN');
  createUser('Docente de prueba', 'docente@instituto.cl', 'Docente123', 'TEACHER');
  createUser('Estudiante Demo', 'estudiante@instituto.cl', 'Estudiante123', 'STUDENT');
  createUser('Ana Pérez', 'ana@instituto.cl', 'Admin1234', 'STAFF');
}

// Health check
app.get('/health', (_req, res) => res.json({ service: 'auth-service', status: 'OK' }));

// 1. Login
app.post('/api/auth/login', (req, res) => {
  const { email, password } = req.body;
  if (!email || !password) {
    return res.status(400).json({ message: 'Correo y contraseña requeridos' });
  }

  const user = db.prepare('SELECT * FROM users WHERE email = ?').get(String(email).trim());
  if (!user || !safeEqual(hashPassword(String(password), user.salt), user.password_hash)) {
    return res.status(401).json({ message: 'Correo o contraseña incorrectos' });
  }
  res.json(publicUser(user));
});

// 2. Registro
app.post('/api/auth/register', (req, res) => {
  const { name, email, password, profile } = req.body;
  if (!name || !email || !password || !profile) {
    return res.status(400).json({ message: 'Todos los campos son obligatorios' });
  }
  const error = validateName(name) || validateEmail(email) || validatePassword(password);
  if (error) return res.status(400).json({ message: error });
  if (!SELF_REGISTRABLE.includes(profile)) {
    return res.status(400).json({ message: 'Ese perfil no se puede elegir al registrarse' });
  }

  const existing = db.prepare('SELECT id FROM users WHERE email = ?').get(email.trim());
  if (existing) {
    return res.status(409).json({ message: 'Este correo ya está registrado' });
  }

  const result = createUser(name, email, password, profile);
  res.status(201).json({
    id: Number(result.lastInsertRowid),
    name: name.trim(),
    email: email.trim(),
    password: '',
    profile
  });
});

// 3a. Recuperación de contraseña, paso 1: pedir un código de verificación
app.post('/api/auth/forgot-password', (req, res) => {
  const email = String(req.body.email ?? '').trim();
  const emailError = validateEmail(email);
  if (emailError) return res.status(400).json({ message: emailError });

  const user = db.prepare('SELECT id FROM users WHERE email = ?').get(email);
  if (!user) {
    return res.status(404).json({ message: 'No existe una cuenta asociada a ese correo' });
  }

  const code = String(crypto.randomInt(0, 1000000)).padStart(6, '0');
  const salt = crypto.randomBytes(16).toString('hex');
  db.prepare(
    'INSERT OR REPLACE INTO password_resets (email, code_hash, salt, expires_at, attempts) VALUES (?, ?, ?, ?, 0)'
  ).run(email, hashPassword(code, salt), salt, Date.now() + RESET_TTL_MS);

  const body = { message: 'Te enviamos un código de verificación. Vence en 10 minutos.' };
  if (DEMO_MODE) {
    body.devCode = code; // simula el correo; NO se devuelve con DEMO_MODE=false
    console.log(`[auth-service] (demo) código de recuperación de ${email}: ${code}`);
  }
  res.json(body);
});

// 3b. Recuperación de contraseña, paso 2: cambiarla con el código
app.post('/api/auth/reset-password', (req, res) => {
  const email = String(req.body.email ?? '').trim();
  const { code, newPassword } = req.body;
  if (!email || !code || !newPassword) {
    return res.status(400).json({ message: 'Correo, código y nueva contraseña son obligatorios' });
  }
  const passwordError = validatePassword(newPassword);
  if (passwordError) return res.status(400).json({ message: passwordError });

  const reset = db.prepare('SELECT * FROM password_resets WHERE email = ?').get(email);
  if (!reset) {
    return res.status(400).json({ message: 'Primero solicita un código de verificación' });
  }
  if (Date.now() > reset.expires_at) {
    db.prepare('DELETE FROM password_resets WHERE email = ?').run(email);
    return res.status(400).json({ message: 'El código venció. Solicita uno nuevo' });
  }
  if (reset.attempts >= RESET_MAX_ATTEMPTS) {
    db.prepare('DELETE FROM password_resets WHERE email = ?').run(email);
    return res.status(429).json({ message: 'Demasiados intentos. Solicita un código nuevo' });
  }
  if (!safeEqual(hashPassword(String(code).trim(), reset.salt), reset.code_hash)) {
    db.prepare('UPDATE password_resets SET attempts = attempts + 1 WHERE email = ?').run(email);
    return res.status(400).json({ message: 'El código no es correcto' });
  }

  const user = db.prepare('SELECT id FROM users WHERE email = ?').get(email);
  if (!user) return res.status(404).json({ message: 'No existe una cuenta asociada a ese correo' });

  const salt = crypto.randomBytes(16).toString('hex');
  db.prepare('UPDATE users SET password_hash = ?, salt = ? WHERE id = ?')
    .run(hashPassword(newPassword, salt), salt, user.id);
  db.prepare('DELETE FROM password_resets WHERE email = ?').run(email); // el código es de un solo uso

  res.json({ message: 'Contraseña actualizada correctamente' });
});

// 4. Modificación de perfil: nombre y/o contraseña (para cambiarla se exige la actual)
app.put('/api/auth/users/:id', (req, res) => {
  const id = Number(req.params.id);
  const { name, currentPassword, newPassword } = req.body;

  const user = db.prepare('SELECT * FROM users WHERE id = ?').get(id);
  if (!user) {
    return res.status(404).json({ message: 'Usuario no encontrado' });
  }

  let updatedName = user.name;
  if (name !== undefined && name !== null) {
    const nameError = validateName(name);
    if (nameError) return res.status(400).json({ message: nameError });
    updatedName = String(name).trim();
  }

  const changingPassword = newPassword !== undefined && newPassword !== null && newPassword !== '';
  if (changingPassword) {
    if (!currentPassword) {
      return res.status(400).json({ message: 'Ingresa tu contraseña actual para cambiarla' });
    }
    if (!safeEqual(hashPassword(String(currentPassword), user.salt), user.password_hash)) {
      return res.status(401).json({ message: 'La contraseña actual es incorrecta' });
    }
    const passwordError = validatePassword(newPassword);
    if (passwordError) return res.status(400).json({ message: passwordError });

    const salt = crypto.randomBytes(16).toString('hex');
    db.prepare('UPDATE users SET name = ?, password_hash = ?, salt = ? WHERE id = ?')
      .run(updatedName, hashPassword(newPassword, salt), salt, id);
  } else {
    db.prepare('UPDATE users SET name = ? WHERE id = ?').run(updatedName, id);
  }

  res.json(publicUser(user, { name: updatedName }));
});

// 5. Buscar por ID
app.get('/api/auth/users/:id', (req, res) => {
  const user = db.prepare('SELECT id, name, email, profile FROM users WHERE id = ?')
    .get(Number(req.params.id));
  if (!user) {
    return res.status(404).json({ message: 'Usuario no encontrado' });
  }
  res.json({ ...user, password: '' });
});

app.listen(PORT, () => {
  console.log(`[auth-service] corriendo en http://localhost:${PORT}`);
});

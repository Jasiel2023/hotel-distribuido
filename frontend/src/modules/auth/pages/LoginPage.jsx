import { useState } from 'react'

function LoginPage({ onLogin }) {
  const [correo, setCorreo] = useState('')
  const [clave, setClave] = useState('')
  const [error, setError] = useState('')
  const [loading, setLoading] = useState(false)

  async function submit(event) {
    event.preventDefault()
    setError('')
    setLoading(true)
    try {
      await onLogin({ correo, clave })
    } catch (loginError) {
      setError(loginError.message)
    } finally {
      setLoading(false)
    }
  }

  return (
    <main className="login-page">
      <section className="login-visual">
        <div className="login-visual-content">
          <div className="brand brand-light"><span className="brand-mark">H</span><div><strong>Hotel</strong><span>distribuido</span></div></div>
          <div className="visual-message"><span className="eyebrow">RESERVAS SIN FRONTERAS</span><h1>Una experiencia, todas tus sucursales.</h1><p>Administra disponibilidad y reservas desde un solo lugar, con la confianza de una plataforma coordinada.</p></div>
          <div className="visual-foot"><span className="pulse-dot" /> Operacion distribuida en tiempo real</div>
        </div>
      </section>
      <section className="login-panel">
        <div className="login-card">
          <span className="eyebrow eyebrow-dark">BIENVENIDO DE VUELTA</span>
          <h2>Inicia sesion</h2>
          <p className="login-subtitle">Ingresa a tu espacio de gestion hotelera.</p>
          <form onSubmit={submit}>
            <label htmlFor="correo">Correo electronico</label>
            <input id="correo" type="email" value={correo} onChange={(event) => setCorreo(event.target.value)} placeholder="tu@hotel.com" autoComplete="email" required />
            <div className="label-row"><label htmlFor="clave">Contrasena</label><button type="button" className="text-button">¿La olvidaste?</button></div>
            <input id="clave" type="password" value={clave} onChange={(event) => setClave(event.target.value)} placeholder="Ingresa tu contrasena" autoComplete="current-password" required />
            {error && <div className="form-error" role="alert">{error}</div>}
            <button className="primary-button" type="submit" disabled={loading}>{loading ? 'Verificando...' : 'Entrar al sistema'}<span>→</span></button>
          </form>
          <p className="login-note">El acceso es validado de forma segura por el API Gateway.</p>
        </div>
      </section>
    </main>
  )
}

export default LoginPage

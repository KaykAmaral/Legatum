import { useEffect, useState } from 'react'

const demoSessionId = '00000000-0000-0000-0000-000000000001'
const demoPassword = 'legatum-demo'
const demoAccounts = [
  { label: 'Titular', email: 'titular@legatum.demo' },
  { label: 'Beneficiário', email: 'beneficiario@legatum.demo' },
  { label: 'Confirmador', email: 'confirmador@legatum.demo' },
  { label: 'Confirmador 2', email: 'confirmador2@legatum.demo' },
  { label: 'Analista', email: 'analista@legatum.demo' },
  { label: 'Executor', email: 'executor@legatum.demo' },
]

type CurrentUser = { fullName: string; email: string; role: string }
type CsrfResponse = { parameterName: string; token: string }

async function getCsrf() {
  const response = await fetch('/api/auth/csrf', { credentials: 'include' })
  if (!response.ok) throw new Error('Não foi possível iniciar uma sessão segura.')
  return (await response.json()) as CsrfResponse
}

function App() {
  const [email, setEmail] = useState(demoAccounts[0].email)
  const [password, setPassword] = useState(demoPassword)
  const [currentUser, setCurrentUser] = useState<CurrentUser | null>(null)
  const [message, setMessage] = useState('')
  const [loading, setLoading] = useState(false)

  useEffect(() => {
    fetch('/api/auth/me', { credentials: 'include' }).then(async (response) => {
      if (response.ok) setCurrentUser((await response.json()) as CurrentUser)
    })
  }, [])

  async function login(event: React.FormEvent<HTMLFormElement>) {
    event.preventDefault()
    setLoading(true)
    setMessage('')
    try {
      const csrf = await getCsrf()
      const body = new URLSearchParams({
        username: `${demoSessionId}|${email}`,
        password,
        [csrf.parameterName]: csrf.token,
      })
      const response = await fetch('/api/auth/login', {
        method: 'POST',
        credentials: 'include',
        headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
        body,
      })
      if (!response.ok) throw new Error('Credenciais inválidas.')
      const me = await fetch('/api/auth/me', { credentials: 'include' })
      if (!me.ok) throw new Error('A sessão não pôde ser confirmada.')
      setCurrentUser((await me.json()) as CurrentUser)
    } catch (error) {
      setMessage(error instanceof Error ? error.message : 'Não foi possível entrar.')
    } finally {
      setLoading(false)
    }
  }

  async function logout() {
    setLoading(true)
    try {
      const csrf = await getCsrf()
      const body = new URLSearchParams({ [csrf.parameterName]: csrf.token })
      await fetch('/api/auth/logout', {
        method: 'POST',
        credentials: 'include',
        headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
        body,
      })
      setCurrentUser(null)
    } finally {
      setLoading(false)
    }
  }

  return (
    <main className="min-h-screen bg-slate-950 px-5 py-10 text-slate-100">
      <div className="mx-auto grid max-w-6xl gap-8 lg:grid-cols-[1.05fr_0.95fr]">
        <section className="flex flex-col justify-center">
          <p className="text-sm font-semibold uppercase tracking-[0.25em] text-indigo-300">Cartório digital</p>
          <h1 className="mt-4 text-5xl font-bold tracking-tight">Legatum</h1>
          <p className="mt-5 max-w-xl text-lg leading-8 text-slate-300">
            Ambiente demonstrativo. Escolha um dos cinco perfis abaixo para testar as permissões do sistema.
          </p>
          <div className="mt-8 grid gap-3 sm:grid-cols-2">
            {demoAccounts.map((account) => (
              <button
                className="rounded-xl border border-slate-700 bg-slate-900 p-4 text-left transition hover:border-indigo-400 hover:bg-slate-800"
                key={account.email}
                onClick={() => { setEmail(account.email); setPassword(demoPassword) }}
                type="button"
              >
                <span className="block font-semibold text-white">{account.label}</span>
                <span className="mt-1 block text-sm text-slate-400">{account.email}</span>
              </button>
            ))}
          </div>
          <div className="mt-5 rounded-xl border border-amber-400/30 bg-amber-400/10 p-4 text-sm text-amber-100">
            <strong>Credenciais públicas da demonstração:</strong> selecione um perfil e use a senha{' '}
            <code className="rounded bg-slate-950 px-2 py-1">{demoPassword}</code>.
          </div>
        </section>

        <section className="self-center rounded-2xl bg-white p-7 text-slate-900 shadow-2xl shadow-indigo-950/40">
          {currentUser ? (
            <div>
              <p className="text-sm font-semibold uppercase tracking-wide text-emerald-700">Sessão autenticada</p>
              <h2 className="mt-3 text-2xl font-bold">{currentUser.fullName}</h2>
              <p className="mt-2 text-slate-600">{currentUser.email}</p>
              <p className="mt-1 text-sm font-medium text-indigo-700">Perfil: {currentUser.role}</p>
              <button className="mt-7 w-full rounded-lg border border-slate-300 px-4 py-3 font-semibold hover:bg-slate-50 disabled:opacity-60" disabled={loading} onClick={logout} type="button">
                Sair da demonstração
              </button>
            </div>
          ) : (
            <form onSubmit={login}>
              <h2 className="text-2xl font-bold">Entrar na demonstração</h2>
              <p className="mt-2 text-sm leading-6 text-slate-600">As contas abaixo são fictícias e existem somente para avaliação do projeto.</p>
              <label className="mt-6 block text-sm font-semibold" htmlFor="email">E-mail</label>
              <input autoComplete="username" className="mt-2 w-full rounded-lg border border-slate-300 px-4 py-3 outline-none focus:border-indigo-600 focus:ring-2 focus:ring-indigo-200" id="email" onChange={(event) => setEmail(event.target.value)} required type="email" value={email} />
              <label className="mt-5 block text-sm font-semibold" htmlFor="password">Senha</label>
              <input autoComplete="current-password" className="mt-2 w-full rounded-lg border border-slate-300 px-4 py-3 outline-none focus:border-indigo-600 focus:ring-2 focus:ring-indigo-200" id="password" onChange={(event) => setPassword(event.target.value)} required type="password" value={password} />
              {message && <p className="mt-4 text-sm font-medium text-red-700" role="alert">{message}</p>}
              <button className="mt-6 w-full rounded-lg bg-indigo-700 px-4 py-3 font-semibold text-white hover:bg-indigo-600 disabled:opacity-60" disabled={loading} type="submit">
                {loading ? 'Entrando…' : 'Entrar'}
              </button>
            </form>
          )}
        </section>
      </div>
    </main>
  )
}

export default App

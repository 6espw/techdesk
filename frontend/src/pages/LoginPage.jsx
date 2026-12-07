import { Navigate, useLocation, useNavigate } from 'react-router';
import { useAuth } from '../auth/AuthContext.jsx';
import Button from '../components/Button.jsx';
import { Field, Input, useForm } from '../components/Form.jsx';
import Icon from '../components/Icon.jsx';
import { Alert, LoadingState } from '../components/States.jsx';

const HIGHLIGHTS = [
  { icon: 'ticket', text: 'Incident and request tracking with full activity history' },
  { icon: 'asset', text: 'Hardware inventory linked to the tickets it causes' },
  { icon: 'network', text: 'IP and MAC address management with conflict detection' },
];

export default function LoginPage() {
  const { user, checkingSession, login } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();
  const form = useForm({ email: '', password: '' });

  if (checkingSession) {
    return <LoadingState label="Checking your session…" fullScreen />;
  }
  if (user) {
    return <Navigate to="/" replace />;
  }

  async function handleSubmit(event) {
    event.preventDefault();
    const loggedIn = await form.submit(() => login(form.values.email, form.values.password));
    if (loggedIn) {
      navigate(location.state?.from ?? '/', { replace: true });
    }
  }

  return (
    <div className="grid min-h-screen lg:grid-cols-[minmax(0,5fr)_minmax(0,7fr)]">
      <aside className="relative isolate hidden flex-col justify-between overflow-hidden bg-navy p-12 text-slate-300 lg:flex">
        <span className="pointer-events-none absolute -z-10 -right-24 -top-24 h-72 w-72 rounded-full bg-primary-solid/30 blur-3xl" aria-hidden="true" />
        <span className="pointer-events-none absolute -z-10 -bottom-32 -left-16 h-80 w-80 rounded-full bg-violet/20 blur-3xl" aria-hidden="true" />
        <div className="flex items-center gap-2.5">
          <span className="flex h-11 w-11 items-center justify-center rounded-xl bg-primary-solid text-base font-bold text-white shadow-lg shadow-black/30">TD</span>
          <span className="text-xl font-bold text-white">TechDesk</span>
        </div>
        <div>
          <p className="text-sm font-semibold uppercase tracking-[0.14em] text-indigo-300">IT Service Management</p>
          <h1 className="mt-4 max-w-md text-[40px] font-bold leading-tight tracking-tight text-white">
            One place for support tickets and the equipment behind them.
          </h1>
          <ul className="mt-8 space-y-4">
            {HIGHLIGHTS.map((item) => (
              <li key={item.icon} className="flex items-start gap-3.5 text-base text-slate-200">
                <span className="flex h-10 w-10 shrink-0 items-center justify-center rounded-xl bg-white/10 text-indigo-200 ring-1 ring-white/15">
                  <Icon name={item.icon} />
                </span>
                <span className="pt-2">{item.text}</span>
              </li>
            ))}
          </ul>
        </div>
        <p className="relative text-sm text-slate-400">Internal use only. Access is logged.</p>
      </aside>

      <main className="flex items-center justify-center bg-canvas px-4 py-12">
        <div className="w-full max-w-md rounded-2xl border border-line bg-surface p-8 shadow-xl sm:p-10">
          <h2 className="text-[30px] font-bold tracking-tight text-ink">Sign in</h2>
          <p className="mt-1.5 text-base text-muted">Use your TechDesk account.</p>

          <form onSubmit={handleSubmit} className="mt-6 space-y-4" noValidate>
            {form.error && <Alert>{form.error.message}</Alert>}
            <Field label="E-mail address" htmlFor="email">
              <Input type="email" autoComplete="username" required autoFocus {...form.bind('email')} />
            </Field>
            <Field label="Password" htmlFor="password">
              <Input type="password" autoComplete="current-password" required {...form.bind('password')} />
            </Field>
            <Button type="submit" className="h-11 w-full text-base" disabled={form.busy || !form.values.email || !form.values.password}>
              {form.busy ? 'Signing in…' : 'Sign in'}
            </Button>
          </form>
        </div>
      </main>
    </div>
  );
}

import { useState, type FormEvent, type ReactElement } from 'react';
import { Link, useLocation, useNavigate } from 'react-router-dom';
import { ApiError, post } from '../../../shared/services/api';
import { useAuth } from '../../../shared/hooks/useAuth';
import { AuthInput } from '../components/AuthInput';
import { AuthButton } from '../components/AuthButton';
import { ThemeToggle } from '../../../shared/components/ThemeToggle';

const MIN_PASSWORD_LENGTH = 12;

export function LoginPage(): ReactElement {
  const navigate = useNavigate();
  const location = useLocation();
  const justRegistered = (location.state as { registered?: boolean } | null)?.registered === true;
  const { refreshUser } = useAuth();

  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [rememberMe, setRememberMe] = useState(false);
  const [formError, setFormError] = useState<string | null>(null);
  const [fieldErrors, setFieldErrors] = useState<{ email?: string; password?: string }>({});
  const [isSubmitting, setIsSubmitting] = useState(false);

  const validate = (): boolean => {
    const errors: { email?: string; password?: string } = {};
    if (!email.trim()) {
      errors.email = 'Email is required';
    } else if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email.trim())) {
      errors.email = 'Please enter a valid email address';
    }
    if (!password) {
      errors.password = 'Password is required';
    } else if (password.length < MIN_PASSWORD_LENGTH) {
      errors.password = `Password must be at least ${MIN_PASSWORD_LENGTH} characters`;
    }
    setFieldErrors(errors);
    return Object.keys(errors).length === 0;
  };

  const handleSubmit = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    setFormError(null);
    if (isSubmitting) return;
    if (!validate()) return;
    setIsSubmitting(true);
    try {
      await post('/auth/login', { email: email.trim(), password });
      await refreshUser();
      navigate('/');
    } catch (error) {
      if (error instanceof ApiError) {
        setFormError(error.message);
      } else {
        setFormError('Something went wrong. Please try again.');
      }
    } finally {
      setIsSubmitting(false);
    }
  };

  return (
    <div className="auth-shell">
      <div className="auth-toolbar">
        <ThemeToggle />
      </div>
      <div className="auth-split">
        <div className="auth-brand">
          <div className="brand-mark" aria-hidden="true">T</div>
          <h1>Ticketing Platform</h1>
          <p>A calm, organized workspace for teams helping customers.</p>
        </div>
        <div className="auth-form-wrap">
          <div className="auth-card">
            <div className="auth-mobile-brand">
              <div className="brand-mark" aria-hidden="true">T</div>
              <h1>Welcome back</h1>
              <p>Sign in to continue to your workspace.</p>
            </div>
            <div className="auth-header">
              <h2>Welcome back</h2>
              <p>Sign in to continue to your workspace.</p>
            </div>
            <form onSubmit={handleSubmit} noValidate>
              {justRegistered && (
                <div className="auth-success" role="status">
                  Account created successfully. Please sign in.
                </div>
              )}
              {formError && <div className="auth-error" role="alert">{formError}</div>}
              <AuthInput
                label="Email"
                value={email}
                onChange={setEmail}
                placeholder="you@example.com"
                type="email"
                error={fieldErrors.email}
                autoComplete="email"
              />
              <AuthInput
                label="Password"
                value={password}
                onChange={setPassword}
                type="password"
                error={fieldErrors.password}
                autoComplete="current-password"
              />
              <div className="auth-remember">
                <input
                  id="remember-me"
                  type="checkbox"
                  checked={rememberMe}
                  onChange={(event) => setRememberMe(event.target.checked)}
                />
                <label htmlFor="remember-me">Remember me</label>
              </div>
              <div className="auth-link-row">
                <a href="#" onClick={(event) => event.preventDefault()}>
                  Forgot password?
                </a>
              </div>
              <AuthButton type="submit" disabled={isSubmitting}>
                {isSubmitting ? 'Signing in...' : 'Sign In'}
              </AuthButton>
            </form>
            <div className="auth-footer">
              Don&apos;t have an account? <Link to="/register">Create one</Link>
            </div>
          </div>
        </div>
      </div>
    </div>
  );
}

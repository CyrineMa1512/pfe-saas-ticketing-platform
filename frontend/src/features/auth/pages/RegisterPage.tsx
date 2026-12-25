import { useState, type FormEvent, type ReactElement } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { ApiError, post } from '../../../shared/services/api';
import { AuthInput } from '../components/AuthInput';
import { AuthButton } from '../components/AuthButton';
import { ThemeToggle } from '../../../shared/components/ThemeToggle';

const MIN_PASSWORD_LENGTH = 12;

interface RegisterFieldErrors {
  displayName?: string;
  email?: string;
  password?: string;
  confirmPassword?: string;
}

export function RegisterPage(): ReactElement {
  const navigate = useNavigate();
  const [displayName, setDisplayName] = useState('');
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [confirmPassword, setConfirmPassword] = useState('');
  const [formError, setFormError] = useState<string | null>(null);
  const [fieldErrors, setFieldErrors] = useState<RegisterFieldErrors>({});
  const [isSubmitting, setIsSubmitting] = useState(false);

  const validate = (): boolean => {
    const errors: RegisterFieldErrors = {};
    if (!displayName.trim()) {
      errors.displayName = 'Display name is required';
    }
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
    if (!confirmPassword) {
      errors.confirmPassword = 'Please confirm your password';
    } else if (confirmPassword !== password) {
      errors.confirmPassword = 'Passwords do not match';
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
      await post('/auth/register', {
        email: email.trim(),
        displayName: displayName.trim(),
        password,
      });
      navigate('/login', { state: { registered: true } });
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
          <p>Join the team helping customers better.</p>
        </div>
        <div className="auth-form-wrap">
          <div className="auth-card">
            <div className="auth-mobile-brand">
              <div className="brand-mark" aria-hidden="true">T</div>
              <h1>Create account</h1>
              <p>Start your support workspace today.</p>
            </div>
            <div className="auth-header">
              <h2>Create account</h2>
              <p>Tell us a little about you to get started.</p>
            </div>
            <form onSubmit={handleSubmit} noValidate>
              {formError && <div className="auth-error" role="alert">{formError}</div>}
              <AuthInput
                label="Display name"
                value={displayName}
                onChange={setDisplayName}
                placeholder="Your name"
                error={fieldErrors.displayName}
                autoComplete="name"
              />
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
                autoComplete="new-password"
              />
              <AuthInput
                label="Confirm password"
                value={confirmPassword}
                onChange={setConfirmPassword}
                type="password"
                error={fieldErrors.confirmPassword}
                autoComplete="new-password"
              />
              <AuthButton type="submit" disabled={isSubmitting}>
                {isSubmitting ? 'Creating account...' : 'Create Account'}
              </AuthButton>
            </form>
            <div className="auth-footer">
              Already have an account? <Link to="/login">Sign in</Link>
            </div>
          </div>
        </div>
      </div>
    </div>
  );
}

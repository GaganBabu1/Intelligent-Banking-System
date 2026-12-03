import { useState } from 'react';
import { useNavigate, Link } from 'react-router-dom';
import { useAuth } from '../context/AuthContext';
import { useNotification } from '../context/NotificationContext';
import { validateEmail, validatePassword } from '../utils/validation';
import Brand from './Brand';
import '../styles/Auth.css';

const Login = () => {
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [showPassword, setShowPassword] = useState(false);
  const [errors, setErrors] = useState({});
  const [loading, setLoading] = useState(false);
  const navigate = useNavigate();
  const { login } = useAuth();
  const { showError, showSuccess } = useNotification();

  const validateForm = () => {
    const newErrors = {};

    const emailValidation = validateEmail(email);
    if (!emailValidation.isValid) {
      newErrors.email = emailValidation.error;
    }

    const passwordValidation = validatePassword(password);
    if (!passwordValidation.isValid) {
      newErrors.password = passwordValidation.error;
    }

    setErrors(newErrors);
    return Object.keys(newErrors).length === 0;
  };

  const handleSubmit = async (e) => {
    e.preventDefault();

    if (!validateForm()) {
      showError('Please fix the errors below');
      return;
    }

    setLoading(true);

    try {
      const authenticatedUser = await login(email, password);
      showSuccess('Login successful! Welcome back.');
      navigate(authenticatedUser.role === 'ADMIN' ? '/admin' : '/');
    } catch (err) {
      const errorMsg = err.error || err.message || 'Login failed';
      showError(errorMsg);
      console.error('Login error:', err);
    } finally {
      setLoading(false);
    }
  };

  return (
    <main className="auth-screen auth-screen-login">
      <section className="auth-brand-panel">
        <Link className="brand-link" to="/" aria-label="BankHub home">
          <Brand />
        </Link>
        <div className="auth-brand-copy">
          <p className="eyebrow"><span className="eyebrow-dot" /> YOUR MONEY. YOUR TERMS.</p>
          <h1>Welcome back to BankHub.</h1>
          <p>Sign in to manage your accounts, verify balances, and authorize transfers.</p>
        </div>
        <div className="security-pill">
          <span className="status-dot" />
          <span>256-BIT ENCRYPTED SESSION</span>
        </div>
      </section>

      <section className="auth-form-panel">
        <div className="auth-card auth-card-login">
          <div className="auth-header">
            <p className="form-kicker">BANKHUB ACCOUNT</p>
            <h2>Sign In</h2>
            <p>Enter your credentials to continue securely.</p>
          </div>

          <form onSubmit={handleSubmit}>
            <div className="form-group">
              <label htmlFor="email">Email Address</label>
              <input
                type="email"
                id="email"
                placeholder="your@email.com"
                value={email}
                onChange={(e) => setEmail(e.target.value)}
                required
                disabled={loading}
                aria-invalid={!!errors.email}
              />
              {errors.email && <span className="form-hint form-error">{errors.email}</span>}
            </div>

            <div className="form-group">
              <label htmlFor="password">Password</label>
              <div className="password-field">
                <input
                  type={showPassword ? 'text' : 'password'}
                  id="password"
                  placeholder="Enter your password"
                  value={password}
                  onChange={(e) => setPassword(e.target.value)}
                  required
                  disabled={loading}
                  aria-invalid={!!errors.password}
                />
                <button
                  className="password-toggle"
                  type="button"
                  onClick={() => setShowPassword((visible) => !visible)}
                  aria-label={showPassword ? 'Hide password' : 'Show password'}
                  aria-pressed={showPassword}
                  disabled={loading}
                >
                  {showPassword ? (
                    <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M3 3l18 18M10.6 10.7a2 2 0 0 0 2.7 2.7M9.9 5.2A10.7 10.7 0 0 1 12 5c5.5 0 9 7 9 7a15.7 15.7 0 0 1-3.1 3.8M6.2 6.3C3.9 8 3 12 3 12s3.5 7 9 7a9.9 9.9 0 0 0 3-.5" /></svg>
                  ) : (
                    <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M3 12s3.5-7 9-7 9 7 9 7-3.5 7-9 7-9-7-9-7Z" /><circle cx="12" cy="12" r="2.5" /></svg>
                  )}
                </button>
              </div>
              {errors.password && <span className="form-hint form-error">{errors.password}</span>}
            </div>

            <button type="submit" className="button button-primary auth-submit" disabled={loading}>
              {loading ? 'Signing in...' : 'Sign In'}
            </button>
          </form>

          <div className="auth-footer">
            <p>Don't have an account? <Link to="/register">Create Account</Link></p>
          </div>
        </div>
      </section>
    </main>
  );
};

export default Login;

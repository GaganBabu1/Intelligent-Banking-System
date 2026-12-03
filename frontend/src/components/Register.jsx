import { useState } from 'react';
import { useNavigate, Link } from 'react-router-dom';
import { useAuth } from '../context/AuthContext';
import { useNotification } from '../context/NotificationContext';
import {
  validateName,
  validateEmail,
  validatePhone,
  validatePassword,
  validatePasswordMatch,
} from '../utils/validation';
import Brand from './Brand';
import '../styles/Auth.css';

const Register = () => {
  const [formData, setFormData] = useState({
    firstName: '',
    lastName: '',
    email: '',
    phoneNumber: '',
    address: '',
    password: '',
    confirmPassword: '',
  });
  const [errors, setErrors] = useState({});
  const [loading, setLoading] = useState(false);
  const navigate = useNavigate();
  const { register } = useAuth();
  const { showError, showSuccess } = useNotification();

  const handleChange = (e) => {
    const { name, value } = e.target;
    setFormData((prev) => ({
      ...prev,
      [name]: value,
    }));
    
    if (errors[name]) {
      setErrors((prev) => ({
        ...prev,
        [name]: '',
      }));
    }
  };

  const validateForm = () => {
    const newErrors = {};

    const firstNameValidation = validateName(formData.firstName);
    if (!firstNameValidation.isValid) {
      newErrors.firstName = firstNameValidation.error;
    }

    const lastNameValidation = validateName(formData.lastName);
    if (!lastNameValidation.isValid) {
      newErrors.lastName = lastNameValidation.error;
    }

    const emailValidation = validateEmail(formData.email);
    if (!emailValidation.isValid) {
      newErrors.email = emailValidation.error;
    }

    const phoneValidation = validatePhone(formData.phoneNumber);
    if (!phoneValidation.isValid) {
      newErrors.phoneNumber = phoneValidation.error;
    }

    const passwordValidation = validatePassword(formData.password);
    if (!passwordValidation.isValid) {
      newErrors.password = passwordValidation.error;
    }

    const passwordMatchValidation = validatePasswordMatch(
      formData.password,
      formData.confirmPassword
    );
    if (!passwordMatchValidation.isValid) {
      newErrors.confirmPassword = passwordMatchValidation.error;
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
      
      const { confirmPassword: _confirmPassword, ...registerData } = formData;
      await register(registerData);
      showSuccess('Account created successfully! Redirecting to dashboard...');
      navigate('/');
    } catch (err) {
      const errorMsg = err.error || err.message || 'Registration failed';
      showError(errorMsg);
      console.error('Register error:', err);
    } finally {
      setLoading(false);
    }
  };

  return (
    <main className="auth-screen auth-screen-register">
      <section className="auth-brand-panel">
        <Link className="brand-link" to="/" aria-label="BankHub home">
          <Brand />
        </Link>
        <div className="auth-brand-copy">
          <p className="eyebrow"><span className="eyebrow-dot" /> BANKING, REFINED</p>
          <h1>Open your private ledger.</h1>
          <p>Create your BankHub profile to open accounts, track daily transfer limits, and view real-time ledger activity.</p>
          <ul className="benefit-list">
            <li><span aria-hidden="true">✓</span>Instant account setup</li>
            <li><span aria-hidden="true">✓</span>₹1,00,000 daily transfer protection</li>
            <li><span aria-hidden="true">✓</span>Complete audit history</li>
          </ul>
        </div>
      </section>

      <section className="auth-form-panel">
        <div className="auth-card auth-card-register">
          <div className="auth-header">
            <p className="form-kicker">GET STARTED WITH BANKHUB</p>
            <h2>Create Account</h2>
            <p>Your private banking profile starts here.</p>
          </div>

          <form onSubmit={handleSubmit}>
            <div className="register-grid">
            <div className="form-group">
              <label htmlFor="firstName">First Name *</label>
              <input
                type="text"
                id="firstName"
                name="firstName"
                placeholder="John"
                value={formData.firstName}
                onChange={handleChange}
                required
                disabled={loading}
                aria-invalid={!!errors.firstName}
              />
              {errors.firstName && <span className="form-hint form-error">{errors.firstName}</span>}
            </div>

            <div className="form-group">
              <label htmlFor="lastName">Last Name *</label>
              <input
                type="text"
                id="lastName"
                name="lastName"
                placeholder="Doe"
                value={formData.lastName}
                onChange={handleChange}
                required
                disabled={loading}
                aria-invalid={!!errors.lastName}
              />
              {errors.lastName && <span className="form-hint form-error">{errors.lastName}</span>}
            </div>

              <div className="form-group">
                <label htmlFor="email">Email Address *</label>
                <input
                  type="email"
                  id="email"
                  name="email"
                  placeholder="john@example.com"
                  value={formData.email}
                  onChange={handleChange}
                  required
                  disabled={loading}
                  aria-invalid={!!errors.email}
                />
                {errors.email && <span className="form-hint form-error">{errors.email}</span>}
              </div>

              <div className="form-group">
                <label htmlFor="phoneNumber">Phone Number *</label>
                <input
                  type="tel"
                  id="phoneNumber"
                  name="phoneNumber"
                  placeholder="+1-234-567-8900"
                  value={formData.phoneNumber}
                  onChange={handleChange}
                  required
                  disabled={loading}
                  aria-invalid={!!errors.phoneNumber}
                />
                {errors.phoneNumber && <span className="form-hint form-error">{errors.phoneNumber}</span>}
              </div>

              <div className="form-group form-group-wide">
                <label htmlFor="address">Address</label>
                <textarea
                  id="address"
                  name="address"
                  placeholder="Your address"
                  value={formData.address}
                  onChange={handleChange}
                  disabled={loading}
                />
              </div>

              <div className="form-group">
                <label htmlFor="password">Password *</label>
                <input
                  type="password"
                  id="password"
                  name="password"
                  placeholder="Min 8 characters"
                  value={formData.password}
                  onChange={handleChange}
                  required
                  disabled={loading}
                  aria-invalid={!!errors.password}
                />
                {errors.password && <span className="form-hint form-error">{errors.password}</span>}
              </div>

              <div className="form-group">
                <label htmlFor="confirmPassword">Confirm Password *</label>
                <input
                  type="password"
                  id="confirmPassword"
                  name="confirmPassword"
                  placeholder="Re-enter password"
                  value={formData.confirmPassword}
                  onChange={handleChange}
                  required
                  disabled={loading}
                  aria-invalid={!!errors.confirmPassword}
                />
                {errors.confirmPassword && <span className="form-hint form-error">{errors.confirmPassword}</span>}
              </div>
            </div>

            <button type="submit" className="button button-primary auth-submit" disabled={loading}>
              {loading ? 'Creating Account...' : 'Create Account'}
            </button>
          </form>

          <div className="auth-footer">
            <p>Already have an account? <Link to="/login">Sign In</Link></p>
          </div>
        </div>
      </section>
    </main>
  );
};

export default Register;
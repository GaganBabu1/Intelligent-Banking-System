import { useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { useAuth } from '../context/AuthContext';
import { useNotification } from '../context/NotificationContext';
import { accountAPI } from '../services/api';
import { validateAccountName, validateAmount } from '../utils/validation';
import '../styles/MoneyMovement.css';

const CreateAccount = () => {
  const navigate = useNavigate();
  const { user } = useAuth();
  const { showError, showSuccess } = useNotification();
  
  
  const initialName = user ? [user.firstName, user.lastName].filter(Boolean).join(' ').trim() : '';

 
  const [formData, setFormData] = useState({
    accountHolderName: initialName,
    balance: '',
  });
  
  const [errors, setErrors] = useState({});
  
  const [error, setError] = useState(''); 
  const [createdAccount, setCreatedAccount] = useState(null);
  const [loading, setLoading] = useState(false);

  const handleChange = (event) => {
    const { name, value } = event.target;
    setFormData(prev => ({
      ...prev,
      [name]: value,
    }));
    
    if (errors[name]) {
      setErrors(prev => ({
        ...prev,
        [name]: '',
      }));
    }
  };

  const validateForm = () => {
    const newErrors = {};

    const nameValidation = validateAccountName(formData.accountHolderName);
    if (!nameValidation.isValid) {
      newErrors.accountHolderName = nameValidation.error;
    }

    const amountValidation = validateAmount(formData.balance, { min: 1, max: 10000000 });
    if (!amountValidation.isValid) {
      newErrors.balance = amountValidation.error;
    }

    setErrors(newErrors);
    return Object.keys(newErrors).length === 0;
  };

  const handleSubmit = async (event) => {
    event.preventDefault();
    setCreatedAccount(null);
    setError(''); 

    if (!validateForm()) {
      showError('Please fix the errors below');
      return;
    }

    try {
      setLoading(true);

      const payload = {
        accountHolderName: formData.accountHolderName.trim(),
        balance: Number(formData.balance),
      };

      const response = await accountAPI.createAccount(payload);
      setCreatedAccount(response.data);
      showSuccess('Account created successfully!');
      setFormData(prev => ({
        ...prev,
        balance: '',
      }));
    } catch (err) {
      const message = err.response?.data?.message || err.message || 'Failed to create account';
      showError(message);
      setError(message); 
    } finally {
      setLoading(false);
    }
  };

  const resetForm = () => {
    setErrors({});
    setError('');
    setCreatedAccount(null);
    setFormData({
      accountHolderName: user ? [user.firstName, user.lastName].filter(Boolean).join(' ').trim() : '',
      balance: '',
    });
  };

  return (
    <div className="money-page">
      <header className="money-page-header">
        <h1>Open New Account</h1>
        <p>Create a new BankHub ledger account with instant activation</p>
      </header>

      {error && <div className="money-alert money-alert-error" role="alert">{error}</div>}

      <div className="money-split-layout create-account-layout">
        <section className="money-card money-form-card">
          {!createdAccount ? (
            <form onSubmit={handleSubmit}>
              <div className="money-field">
                <label htmlFor="accountHolderName">Account Holder Name</label>
                <input
                  type="text"
                  id="accountHolderName"
                  name="accountHolderName"
                  placeholder="Enter account holder name"
                  value={formData.accountHolderName}
                  onChange={handleChange}
                  disabled={loading}
                  required
                  aria-invalid={!!errors.accountHolderName}
                />
                {errors.accountHolderName && <span className="money-field-error">{errors.accountHolderName}</span>}
              </div>

              <div className="money-field">
                <label htmlFor="balance">Initial Deposit (₹)</label>
                <div className="money-input-wrap">
                  <span className="money-input-prefix" aria-hidden="true">₹</span>
                  <input
                    className="money-currency-input"
                    type="number"
                    id="balance"
                    name="balance"
                    placeholder="0.00"
                    value={formData.balance}
                    onChange={handleChange}
                    step="0.01"
                    min="0"
                    disabled={loading}
                    required
                    aria-invalid={!!errors.balance}
                  />
                </div>
                {errors.balance && <span className="money-field-error">{errors.balance}</span>}
                {!errors.balance && (
                  <small>Minimum deposit is ₹1.00; maximum initial deposit is ₹1,00,00,000.</small>
                )}
              </div>

              <div className="money-actions">
                <button type="submit" className="money-primary-button" disabled={loading}>
                  {loading ? 'Creating Account...' : 'Create Account'}
                </button>
                <button type="button" className="money-secondary-button" onClick={() => navigate('/')} disabled={loading}>
                  Cancel
                </button>
              </div>
            </form>
          ) : (
            <div className="money-success-content">
              <div className="money-alert money-alert-success" role="status">Account created successfully.</div>
              <dl className="money-result-list">
                <div><dt>Account Number</dt><dd className="money-mono">ACC-{createdAccount.accountNumber}</dd></div>
                <div><dt>Account Holder</dt><dd>{createdAccount.accountHolderName}</dd></div>
                <div><dt>Initial Balance</dt><dd className="money-mono">₹{Number(createdAccount.balance || 0).toLocaleString('en-IN')}</dd></div>
                {createdAccount.accountStatus && <div><dt>Status</dt><dd>{createdAccount.accountStatus}</dd></div>}
              </dl>
              <div className="money-actions">
                <button type="button" className="money-primary-button" onClick={resetForm}>Create Another Account</button>
                <button type="button" className="money-secondary-button" onClick={() => navigate('/')}>Go to Dashboard</button>
              </div>
            </div>
          )}
        </section>

        <aside className="money-card money-details-card">
          <h2>Account Details</h2>
          <dl className="money-detail-list">
            <div><dt>Daily Transfer Limit</dt><dd className="money-mono">₹1,00,000</dd></div>
            <div>
              <dt>Account Status</dt>
              <dd className="money-status"><span className="money-status-dot" />Instant Activation</dd>
            </div>
            <div><dt>Maintenance Fee</dt><dd>Zero Maintenance Fee</dd></div>
          </dl>
        </aside>
      </div>
    </div>
  );
};

export default CreateAccount;
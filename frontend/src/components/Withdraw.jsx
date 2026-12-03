import { useEffect, useMemo, useRef, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { useAuth } from '../context/AuthContext';
import { accountAPI } from '../services/api';
import '../styles/MoneyMovement.css';

const Withdraw = () => {
  const navigate = useNavigate();
  const { user } = useAuth();
  const [accounts, setAccounts] = useState([]);
  const [formData, setFormData] = useState({
    accountNumber: '',
    amount: ''
  });
  const [response, setResponse] = useState(null);
  const [loading, setLoading] = useState(false);
  const [accountsLoading, setAccountsLoading] = useState(true);
  const [error, setError] = useState('');
  const idempotencyKeyRef = useRef(null);

  const getIdempotencyKey = () => {
    if (!idempotencyKeyRef.current) {
      idempotencyKeyRef.current = crypto.randomUUID();
    }
    return idempotencyKeyRef.current;
  };

  useEffect(() => {
    const loadAccounts = async () => {
      if (!user?.id) {
        setAccountsLoading(false);
        return;
      }

      try {
        const result = await accountAPI.getUserAccounts(user.id);
        const userAccounts = Array.isArray(result.data) ? result.data : [];
        setAccounts(userAccounts);

        if (userAccounts.length === 1) {
          setFormData(prev => ({
            ...prev,
            accountNumber: String(userAccounts[0].accountNumber)
          }));
        }
      } catch (err) {
        setError(err.response?.data?.message || 'Failed to load your accounts');
      } finally {
        setAccountsLoading(false);
      }
    };

    loadAccounts();
  }, [user?.id]);

  const selectedAccount = useMemo(
    () => accounts.find(account => String(account.accountNumber) === String(formData.accountNumber)),
    [accounts, formData.accountNumber]
  );

  const handleChange = (event) => {
    const { name, value } = event.target;
    idempotencyKeyRef.current = null;
    setFormData(prev => ({
      ...prev,
      [name]: value
    }));
  };

  const validateForm = () => {
    if (!formData.accountNumber) {
      setError('Please select an account');
      return false;
    }

    const amount = Number(formData.amount);
    if (!formData.amount || Number.isNaN(amount) || amount <= 0) {
      setError('Please enter a valid amount');
      return false;
    }

    if (amount > 10000000) {
      setError('Amount cannot exceed ₹1,00,00,000');
      return false;
    }

    if (selectedAccount && amount > Number(selectedAccount.balance || 0)) {
      setError('Withdrawal amount cannot exceed the available balance');
      return false;
    }

    return true;
  };

  const handleSubmit = async (event) => {
    event.preventDefault();
    setError('');
    setResponse(null);

    if (!validateForm()) {
      return;
    }

    try {
      setLoading(true);

      const submittedAmount = Number(formData.amount);
      const payload = {
        accountNumber: Number(formData.accountNumber),
        amount: submittedAmount
      };

      const result = await accountAPI.withdraw(payload, getIdempotencyKey());
      setResponse({
        ...result.data,
        transactionAmount: submittedAmount
      });
      setAccounts(prev => prev.map(account => (
        account.accountNumber === result.data.accountNumber
          ? { ...account, balance: result.data.balance }
          : account
      )));
      setFormData(prev => ({
        ...prev,
        amount: ''
      }));
      idempotencyKeyRef.current = null;
    } catch (err) {
      const message = err.response?.data?.message || 'Withdrawal failed. Please try again.';
      setError(message);
    } finally {
      setLoading(false);
    }
  };

  const resetForm = () => {
    setError('');
    idempotencyKeyRef.current = null;
    setResponse(null);
    setFormData({
      accountNumber: accounts.length === 1 ? String(accounts[0].accountNumber) : '',
      amount: ''
    });
  };

  const isBusy = loading || accountsLoading;
  const setQuickAmount = (value) => {
    idempotencyKeyRef.current = null;
    setFormData(prev => ({
      ...prev,
      amount: String(value)
    }));
  };

  return (
    <div className="money-page">
      <header className="money-page-header">
        <h1>Withdraw Money</h1>
        <p>Withdraw funds from your active BankHub account</p>
      </header>

      {error && <div className="money-alert money-alert-error" role="alert">{error}</div>}

      <section className="money-card money-centered-card">
        {!response ? (
          <form onSubmit={handleSubmit}>
            <div className="money-field">
              <label htmlFor="accountNumber">Select Account</label>
              <select
                id="accountNumber"
                name="accountNumber"
                value={formData.accountNumber}
                onChange={handleChange}
                disabled={isBusy || accounts.length === 0}
                required
              >
                <option value="">Choose an account</option>
                {accounts.map(account => (
                  <option key={account.accountNumber} value={account.accountNumber}>
                    ACC-{account.accountNumber} — Available: ₹{Number(account.balance || 0).toLocaleString('en-IN')}
                  </option>
                ))}
              </select>
              {accountsLoading ? (
                <small>Loading your accounts...</small>
              ) : accounts.length === 0 ? (
                <small>No accounts available. Create an account first.</small>
              ) : selectedAccount ? (
                <small>Available balance: <span className="money-mono">₹{Number(selectedAccount.balance || 0).toLocaleString('en-IN')}</span></small>
              ) : null}
            </div>

            <div className="money-field">
              <label htmlFor="amount">Withdrawal Amount (₹)</label>
              <div className="money-input-wrap money-input-large">
                <span className="money-input-prefix" aria-hidden="true">₹</span>
                <input
                  className="money-currency-input"
                  type="number"
                  id="amount"
                  name="amount"
                  placeholder="0.00"
                  value={formData.amount}
                  onChange={handleChange}
                  step="0.01"
                  min="0.01"
                  disabled={isBusy || accounts.length === 0}
                  required
                />
              </div>
              <small>Withdrawals are checked against the current available balance before submission.</small>
            </div>

            <div className="money-quick-amounts" aria-label="Quick withdrawal amounts">
              {[1000, 5000, 10000].map(value => (
                <button
                  key={value}
                  type="button"
                  className="money-quick-chip"
                  onClick={() => setQuickAmount(value)}
                  disabled={isBusy || accounts.length === 0}
                >
                  ₹{value.toLocaleString('en-IN')}
                </button>
              ))}
            </div>

            <div className="money-actions">
              <button type="submit" className="money-primary-button" disabled={isBusy || accounts.length === 0}>
                {loading ? 'Processing...' : 'Confirm Withdrawal'}
              </button>
              <button type="button" className="money-secondary-button" onClick={() => navigate('/')} disabled={isBusy}>
                Cancel
              </button>
            </div>
          </form>
        ) : (
          <div className="money-success-content">
            <div className="money-alert money-alert-success" role="status">Withdrawal successful.</div>
            <dl className="money-result-list">
              <div><dt>Account Number</dt><dd className="money-mono">ACC-{response.accountNumber}</dd></div>
              <div><dt>Account Holder</dt><dd>{response.accountHolderName}</dd></div>
              <div><dt>Amount Withdrawn</dt><dd className="money-mono">-₹{Number(response.transactionAmount).toLocaleString('en-IN', { maximumFractionDigits: 2 })}</dd></div>
              {response.balance !== undefined && <div><dt>Remaining Balance</dt><dd className="money-mono">₹{Number(response.balance).toLocaleString('en-IN', { maximumFractionDigits: 2 })}</dd></div>}
              {response.transactionRef && <div><dt>Transaction Reference</dt><dd className="money-mono">{response.transactionRef}</dd></div>}
            </dl>
            <div className="money-actions">
              <button type="button" onClick={resetForm} className="money-primary-button">Withdraw More Money</button>
              <button type="button" onClick={() => navigate('/history')} className="money-secondary-button">View History</button>
            </div>
          </div>
        )}
      </section>
    </div>
  );
};

export default Withdraw;

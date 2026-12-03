import { useEffect, useMemo, useRef, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { useAuth } from '../context/AuthContext';
import { accountAPI } from '../services/api';
import '../styles/MoneyMovement.css';

const Transfer = () => {
  const navigate = useNavigate();
  const { user } = useAuth();
  const [accounts, setAccounts] = useState([]);
  const [formData, setFormData] = useState({
    fromAccount: '',
    toAccount: '',
    amount: ''
  });
  const [response, setResponse] = useState(null);
  const [isSubmitting, setIsSubmitting] = useState(false);
  const [accountsLoading, setAccountsLoading] = useState(true);
  const [error, setError] = useState('');
  const [showStepUpModal, setShowStepUpModal] = useState(false);
  const [confirmPassword, setConfirmPassword] = useState('');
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
            fromAccount: String(userAccounts[0].accountNumber)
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

  const fromAccountDetails = useMemo(
    () => accounts.find(account => String(account.accountNumber) === String(formData.fromAccount)),
    [accounts, formData.fromAccount]
  );

  const toAccountDetails = useMemo(
    () => accounts.find(account => String(account.accountNumber) === String(formData.toAccount)),
    [accounts, formData.toAccount]
  );

  const dailyRemaining = useMemo(() => {
    if (!fromAccountDetails) return 0;
    return Number(fromAccountDetails.dailyTransferLimit || 0) - Number(fromAccountDetails.dailyTransferUsed || 0);
  }, [fromAccountDetails]);

  const handleChange = (event) => {
    const { name, value } = event.target;
    idempotencyKeyRef.current = null;
    setFormData(prev => ({
      ...prev,
      [name]: value
    }));
  };

  const validateForm = () => {
    if (!formData.fromAccount) {
      setError('Please select a source account');
      return false;
    }

    if (!formData.toAccount) {
      setError('Please enter a recipient account number');
      return false;
    }

    if (String(formData.fromAccount) === String(formData.toAccount)) {
      setError('Source and recipient accounts cannot be the same');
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

    if (fromAccountDetails && amount > Number(fromAccountDetails.balance || 0)) {
      setError('Transfer amount cannot exceed the available balance');
      return false;
    }

    if (amount > dailyRemaining) {
      setError('Transfer amount exceeds your remaining daily transfer limit');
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

    const submittedAmount = Number(formData.amount);
    if (submittedAmount >= 25000 || submittedAmount >= dailyRemaining * 0.8) {
      setConfirmPassword('');
      setShowStepUpModal(true);
      return;
    }
    await submitTransfer();
  };

  const submitTransfer = async (password = '') => {
    try {
      setIsSubmitting(true);

      const submittedAmount = Number(formData.amount);
      const payload = {
        fromAccount: Number(formData.fromAccount),
        toAccount: Number(formData.toAccount),
        amount: submittedAmount,
        confirmPassword: password
      };

      const result = await accountAPI.transfer(payload, getIdempotencyKey());
      setResponse({
        ...result.data,
        transactionAmount: submittedAmount,
        fromAccountNumber: payload.fromAccount,
        toAccountNumber: payload.toAccount
      });
      setAccounts(prev => prev.map(account => (
        account.accountNumber === result.data.accountNumber
          ? {
            ...account,
            balance: result.data.balance,
            dailyTransferUsed: result.data.dailyTransferUsed
          }
          : account
      )));
      setFormData(prev => ({
        ...prev,
        amount: ''
      }));
      idempotencyKeyRef.current = null;
      setConfirmPassword('');
      setShowStepUpModal(false);
    } catch (err) {
      const message = err.response?.data?.message || 'Transfer failed. Please try again.';
      setError(message);
    } finally {
      setIsSubmitting(false);
    }
  };

  const handleStepUpSubmit = async (event) => {
    event.preventDefault();
    if (!confirmPassword.trim()) {
      setError('Please enter your password to authorize this transfer.');
      return;
    }
    setError('');
    await submitTransfer(confirmPassword);
  };

  const closeStepUpModal = () => {
    if (isSubmitting) return;
    setShowStepUpModal(false);
    setConfirmPassword('');
    setError('');
  };

  const resetForm = () => {
    setError('');
    setResponse(null);
    idempotencyKeyRef.current = null;
    setShowStepUpModal(false);
    setConfirmPassword('');
    setFormData({
      fromAccount: accounts.length === 1 ? String(accounts[0].accountNumber) : '',
      toAccount: '',
      amount: ''
    });
  };

  const isBusy = isSubmitting || accountsLoading;
  const dailyUsagePercent = fromAccountDetails?.dailyTransferLimit
    ? Math.min(
      (Number(fromAccountDetails.dailyTransferUsed || 0) / Number(fromAccountDetails.dailyTransferLimit)) * 100,
      100
    )
    : 0;
  const dailyLimit = Number(fromAccountDetails?.dailyTransferLimit || 0);
  const dailyUsed = Number(fromAccountDetails?.dailyTransferUsed || 0);

  return (
    <div className="money-page">
      <header className="money-page-header">
        <h1>Transfer Money</h1>
        <p>Send funds securely between BankHub accounts</p>
      </header>

      {error && !showStepUpModal && (
        <div className="money-alert money-alert-error" role="alert">{error}</div>
      )}

      <div className={`money-split-layout transfer-layout${response ? ' transfer-layout-success' : ''}`}>
        <section className="money-card money-form-card">
          {!response ? (
            <form onSubmit={handleSubmit}>
              <div className="money-field">
                <label htmlFor="fromAccount">From Account</label>
                <select
                  id="fromAccount"
                  name="fromAccount"
                  value={formData.fromAccount}
                  onChange={handleChange}
                  disabled={isBusy || accounts.length === 0}
                  required
                >
                  <option value="">Choose source account</option>
                  {accounts.map(account => (
                    <option key={account.accountNumber} value={account.accountNumber}>
                      ACC-{account.accountNumber} — ₹{Number(account.balance || 0).toLocaleString('en-IN')}
                    </option>
                  ))}
                </select>
                {accountsLoading ? (
                  <small>Loading your accounts...</small>
                ) : fromAccountDetails ? (
                  <small>Available balance: <span className="money-mono">₹{Number(fromAccountDetails.balance || 0).toLocaleString('en-IN')}</span></small>
                ) : null}
              </div>

              <div className="money-field">
                <label htmlFor="toAccount">To Account Number</label>
                <input
                  className="money-mono"
                  type="number"
                  id="toAccount"
                  name="toAccount"
                  placeholder="Recipient account number"
                  value={formData.toAccount}
                  onChange={handleChange}
                  disabled={isBusy || accounts.length === 0}
                  required
                />
                {toAccountDetails ? (
                  <small>Recipient: {toAccountDetails.accountHolderName} | Status: {toAccountDetails.accountStatus}</small>
                ) : (
                  <small>Enter the destination account number.</small>
                )}
              </div>

              <div className="money-field">
                <label htmlFor="amount">Transfer Amount (₹)</label>
                <div className="money-input-wrap">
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
                {fromAccountDetails && (
                  <small>Available balance: ₹{Number(fromAccountDetails.balance || 0).toLocaleString('en-IN')} | Remaining daily limit: ₹{dailyRemaining.toLocaleString('en-IN')}</small>
                )}
              </div>

              <div className="money-actions">
                <button type="submit" className="money-primary-button" disabled={isBusy || accounts.length === 0}>
                  {isSubmitting ? 'Processing Transfer...' : 'Authorize Transfer'}
                </button>
                <button type="button" className="money-secondary-button" onClick={() => navigate('/')} disabled={isBusy}>
                  Cancel
                </button>
              </div>
            </form>
          ) : (
            <div className="money-success-content">
              <div className="money-alert money-alert-success" role="status">Transfer completed successfully.</div>
              <dl className="money-result-list">
                <div>
                  <dt>From Account</dt>
                  <dd className="money-mono">ACC-{response.fromAccountNumber || formData.fromAccount}</dd>
                  <dd>Holder: {response.fromAccountHolderName || fromAccountDetails?.accountHolderName || 'N/A'}</dd>
                </div>
                <div><dt>To Account</dt><dd className="money-mono">ACC-{response.toAccountNumber || formData.toAccount}</dd></div>
                <div><dt>Amount Transferred</dt><dd className="money-mono money-positive">₹{Number(response.transactionAmount).toLocaleString('en-IN', { maximumFractionDigits: 2 })}</dd></div>
                {response.balance !== undefined && <div><dt>Remaining Balance</dt><dd className="money-mono">₹{Number(response.balance).toLocaleString('en-IN', { maximumFractionDigits: 2 })}</dd></div>}
                {response.transactionRef && <div><dt>Transaction Reference</dt><dd className="money-mono">{response.transactionRef}</dd></div>}
              </dl>
              <div className="money-actions">
                <button type="button" onClick={resetForm} className="money-primary-button">Make Another Transfer</button>
                <button type="button" onClick={() => navigate('/history')} className="money-secondary-button">View History</button>
              </div>
            </div>
          )}
        </section>

        {!response && (
          <aside className="money-card money-limit-card">
            <h2>Daily Transfer Limit</h2>
            <div
              className="money-limit-track"
              role="img"
              aria-label={`Daily transfer limit ${dailyUsagePercent.toFixed(0)}% used`}
            >
              <span
                style={{
                  width: `${dailyUsagePercent}%`,
                  backgroundColor: dailyUsagePercent >= 75 ? 'var(--gold)' : 'var(--text-primary)'
                }}
              />
            </div>
            <dl className="money-limit-list">
              <div><dt>Daily Limit:</dt><dd>₹{dailyLimit.toLocaleString('en-IN')}</dd></div>
              <div><dt>Used Today:</dt><dd>₹{dailyUsed.toLocaleString('en-IN')}</dd></div>
              <div><dt>Remaining Today:</dt><dd className="money-limit-remaining">₹{dailyRemaining.toLocaleString('en-IN')}</dd></div>
            </dl>
          </aside>
        )}
      </div>
      {showStepUpModal && (
        <div className="step-up-backdrop">
          <section
            className="step-up-modal"
            role="dialog"
            aria-modal="true"
            aria-labelledby="step-up-title"
          >
            <h2 id="step-up-title">Confirm high-value transfer</h2>
            <p>Enter your BankHub password to authorize this transfer.</p>
            {error && <div className="money-alert money-alert-error" role="alert">{error}</div>}
            <form onSubmit={handleStepUpSubmit}>
              <div className="money-field">
                <label htmlFor="confirmPassword">Password</label>
                <input
                  id="confirmPassword"
                  type="password"
                  autoComplete="current-password"
                  value={confirmPassword}
                  onChange={event => {
                    setConfirmPassword(event.target.value);
                    setError('');
                  }}
                  disabled={isSubmitting}
                  required
                />
              </div>
              <div className="money-actions">
                <button type="submit" className="money-primary-button" disabled={isSubmitting}>
                  {isSubmitting ? 'Verifying...' : 'Confirm Transfer'}
                </button>
                <button
                  type="button"
                  className="money-secondary-button"
                  onClick={closeStepUpModal}
                  disabled={isSubmitting}
                >
                  Cancel
                </button>
              </div>
            </form>
          </section>
        </div>
      )}
    </div>
  );
};

export default Transfer;

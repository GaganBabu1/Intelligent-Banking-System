import { useState, useEffect, useCallback } from 'react';
import { useNavigate } from 'react-router-dom';
import { useAuth } from '../context/AuthContext';
import { useNotification } from '../context/NotificationContext';
import { accountAPI } from '../services/api';
import Loader from './Loader';

const Dashboard = ({ view = 'dashboard' }) => {
  const navigate = useNavigate();
  const { user } = useAuth();
  const { showError, showSuccess } = useNotification();
  const [accounts, setAccounts] = useState([]);
  const [transactions, setTransactions] = useState([]);
  const [insights, setInsights] = useState(null);
  const [insightsLoading, setInsightsLoading] = useState(false);
  const [insightsError, setInsightsError] = useState('');
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [copiedAccount, setCopiedAccount] = useState('');
  const [stats, setStats] = useState({
    totalBalance: 0,
    activeAccountCount: 0,
    recentTransactions: 0
  });
  const isAccountsPage = view === 'accounts';

  const refreshInsights = useCallback(async () => {
    if (!user?.id) return;
    setInsightsLoading(true);
    setInsightsError('');
    try {
      const response = await accountAPI.getInsights();
      setInsights(response.data);
    } catch (insightLoadError) {
      setInsightsError(
        insightLoadError.response?.data?.message || 'Ledger insights are temporarily unavailable.'
      );
    } finally {
      setInsightsLoading(false);
    }
  }, [user?.id]);

  useEffect(() => {
    
    const fetchDashboardData = async () => {
      try {
        
        if (user?.id) {
          const accountsResponse = await accountAPI.getUserAccounts(user.id);
          setAccounts(accountsResponse.data);
          await refreshInsights();

          
          let total = 0;
          let activeCount = 0;
          accountsResponse.data.forEach(acc => {
            if (acc.accountStatus === 'ACTIVE') {
              total += acc.balance;
              activeCount += 1;
            }
          });

          setStats(prev => ({
            ...prev,
            totalBalance: total,
            activeAccountCount: activeCount
          }));

          
          if (accountsResponse.data.length > 0) {
            try {
              const transResponse = await accountAPI.getTransactions(
                accountsResponse.data[0].accountNumber,
                0,
                5
              );
              setTransactions(transResponse.data.content || []);
            } catch {
             
              console.log('Could not fetch transactions');
            }
          }
        }
      } catch (err) {
        setError('Failed to load dashboard data');
        console.error(err);
      } finally {
        setLoading(false); 
      }
    };

    fetchDashboardData();
  }, [user?.id, refreshInsights]);

  const handleAccountClick = (account) => {
    
    console.log('View account details:', account);
  };

  const handleCopyAccount = async (accountNumber) => {
    if (!navigator.clipboard?.writeText) {
      showError('Clipboard access is unavailable in this browser.');
      return;
    }

    try {
      await navigator.clipboard.writeText(String(accountNumber));
      setCopiedAccount(String(accountNumber));
      showSuccess('Account number copied.');
    } catch (copyError) {
      console.error('Could not copy account number:', copyError);
      showError('Could not copy account number.');
    }
  };

  const renderAccountActions = () => (
    <div className="account-action-row">
      {[
        ['Deposit', '/deposit'],
        ['Withdraw', '/withdraw'],
        ['Transfer', '/transfer'],
        ['History', '/history'],
      ].map(([label, path]) => (
        <button key={path} className="account-action-button" type="button" onClick={() => navigate(path)}>
          {label}
        </button>
      ))}
    </div>
  );

  const renderAccountCard = (account, detailed = false) => {
    const dailyTransferLimit = Number(account.dailyTransferLimit || 0);
    const dailyTransferUsed = Number(account.dailyTransferUsed || 0);
    const limitUsage = dailyTransferLimit > 0
      ? Math.min((dailyTransferUsed / dailyTransferLimit) * 100, 100)
      : 0;
    const limitFill = limitUsage >= 75 ? 'var(--gold)' : 'var(--positive)';

    if (detailed) {
      return (
        <article className="account-detail-card" key={account.accountNumber}>
          <div className="account-detail-heading">
            <h3>{account.accountHolderName}</h3>
            <span className="account-status-pill">{account.accountStatus}</span>
          </div>
          <div className="account-number-row">
            <span className="account-number">ACC-{account.accountNumber}</span>
            <button
              className="copy-account-button"
              type="button"
              onClick={() => handleCopyAccount(account.accountNumber)}
              aria-label={`Copy account number ${account.accountNumber}`}
              title={copiedAccount === String(account.accountNumber) ? 'Copied' : 'Copy account number'}
            >
              {copiedAccount === String(account.accountNumber) ? 'Copied' : (
                <svg viewBox="0 0 20 20" aria-hidden="true">
                  <rect x="7" y="6" width="10" height="12" rx="1.5" />
                  <path d="M13 6V4a1.5 1.5 0 0 0-1.5-1.5h-7A1.5 1.5 0 0 0 3 4v9a1.5 1.5 0 0 0 1.5 1.5H7" />
                </svg>
              )}
            </button>
          </div>
          <p className="account-detail-balance">₹{account.balance.toLocaleString()}</p>
          <div className="account-limit">
            <p className="account-limit-label">Daily Transfer Limit</p>
            <div className="account-limit-track">
              <span style={{ width: `${limitUsage}%`, background: limitFill }} />
            </div>
            <p className="account-limit-caption">
              <strong>₹{dailyTransferUsed.toLocaleString()}</strong>
              <span> / ₹{dailyTransferLimit.toLocaleString()} used today</span>
            </p>
          </div>
          {renderAccountActions()}
        </article>
      );
    }

    return (
      <article
        className="account-summary-card"
        key={account.accountNumber}
        onClick={() => handleAccountClick(account)}
      >
        <div className="account-summary-top">
          <div>
            <h3>{account.accountHolderName}</h3>
            <p className="account-number">ACC-{account.accountNumber}</p>
          </div>
          <span className="account-status-pill">{account.accountStatus} <span aria-hidden="true">●</span></span>
        </div>
        <p className="account-summary-balance">₹{account.balance.toLocaleString()}</p>
        <div className="account-summary-limit">
          <div className="account-summary-limit-label">
            <span>Daily Transfer Limit</span>
            <strong>₹{dailyTransferLimit.toLocaleString()}</strong>
          </div>
          <div className="account-limit-track">
            <span style={{ width: `${limitUsage}%`, background: limitFill }} />
          </div>
          <p>₹{dailyTransferUsed.toLocaleString()} used today</p>
        </div>
      </article>
    );
  };

  const memberSince = user?.createdAt
    ? new Date(user.createdAt).toLocaleDateString('en-IN', { month: 'short', year: 'numeric' })
    : '2024';

  return (
    <div className="fade-in banking-page">
      {error && (
        <div className="alert alert-danger">
          <span>⚠️</span>
          <span>{error}</span>
        </div>
      )}

      {isAccountsPage ? (
        <>
          <header className="banking-page-header">
            <div>
              <h1>Your Accounts</h1>
              <p>Overview of all active bank accounts and daily transfer allowances</p>
            </div>
            <button className="button button-primary" type="button" onClick={() => navigate('/create-account')}>
              + Open New Account
            </button>
          </header>

          {loading ? (
            <Loader message="Loading your accounts..." />
          ) : accounts.length > 0 ? (
            <div className="account-details-grid">
              {accounts.map((account) => renderAccountCard(account, true))}
            </div>
          ) : (
            <div className="accounts-empty-state">
              <h2>No bank accounts yet</h2>
              <p>Open your first account to start depositing, withdrawing, and transferring funds.</p>
              <button className="button button-primary" type="button" onClick={() => navigate('/create-account')}>
                + Create Account
              </button>
            </div>
          )}
        </>
      ) : (
        <>
          <header className="banking-page-header">
            <div>
              <h1>Welcome back, {user?.firstName}</h1>
              <p>Manage your accounts and monitor daily transfer limits</p>
            </div>
            <button className="button button-primary" type="button" onClick={() => navigate('/create-account')}>
              + Create Account
            </button>
          </header>

          <section className="kpi-grid" aria-label="Account overview">
            <article className="kpi-card">
              <p>Total Balance</p>
              <strong className="kpi-value">₹{stats.totalBalance.toLocaleString()}</strong>
            </article>
            <article className="kpi-card">
              <p>Active Accounts</p>
              <div className="kpi-count-row">
                <strong className="kpi-value">{stats.activeAccountCount}</strong>
                <span className="account-status-pill"><span aria-hidden="true">●</span> ACTIVE</span>
              </div>
            </article>
            <article className="kpi-card">
              <p>Member Since</p>
              <strong className="kpi-value">{memberSince}</strong>
            </article>
          </section>

          <section className="ledger-insights-card" aria-labelledby="ledger-insights-title">
            <div className="ledger-insights-heading">
              <div>
                <span className="ledger-insights-badge">
                  {insights?.aiGenerated ? 'AI SUMMARY' : 'LEDGER SUMMARY'}
                </span>
                <h2 id="ledger-insights-title">Ledger Insights</h2>
              </div>
              <button
                type="button"
                className="ledger-insights-refresh"
                onClick={refreshInsights}
                disabled={insightsLoading}
              >
                {insightsLoading ? 'Refreshing...' : 'Refresh'}
              </button>
            </div>
            <p className="ledger-insights-copy">
              {insightsLoading && !insights
                ? 'Reviewing your recent account activity...'
                : insightsError || insights?.insight || 'Insights will appear when available.'}
            </p>
            {insights && (
              <div className="ledger-insights-metrics">
                <span>Inflow <strong className="money-mono">₹{Number(insights.totalInflow).toLocaleString('en-IN', { maximumFractionDigits: 2 })}</strong></span>
                <span>Outflow <strong className="money-mono">₹{Number(insights.totalOutflow).toLocaleString('en-IN', { maximumFractionDigits: 2 })}</strong></span>
                <span>Daily limit <strong>{Number(insights.dailyLimitUsagePercent).toLocaleString('en-IN', { maximumFractionDigits: 1 })}% used</strong></span>
              </div>
            )}
          </section>

          <section className="quick-actions-section" aria-labelledby="quick-actions-heading">
            <h2 id="quick-actions-heading" className="banking-section-label">Quick Actions</h2>
            <div className="quick-actions-grid">
              {[
                ['Deposit', '/deposit'],
                ['Withdraw', '/withdraw'],
                ['Transfer', '/transfer'],
                ['History', '/history'],
              ].map(([label, path]) => (
                <button key={path} className="quick-action-button" type="button" onClick={() => navigate(path)}>
                  {label}
                </button>
              ))}
            </div>
          </section>

          <section className="accounts-section" aria-labelledby="your-accounts-heading">
            <div className="section-heading-row">
              <h2 id="your-accounts-heading">Your Accounts</h2>
              <span>{accounts.length} {accounts.length === 1 ? 'account' : 'accounts'}</span>
            </div>
            {loading ? (
              <Loader message="Loading your accounts..." />
            ) : accounts.length > 0 ? (
              <div className="account-summary-grid">
                {accounts.map((account) => renderAccountCard(account))}
              </div>
            ) : (
              <div className="accounts-empty-state">
                <h2>No bank accounts yet</h2>
                <p>Open your first account to start depositing, withdrawing, and transferring funds.</p>
                <button className="button button-primary" type="button" onClick={() => navigate('/create-account')}>
                  + Create Account
                </button>
              </div>
            )}
          </section>

          {transactions.length > 0 && (
            <section className="recent-transactions-section">
              <div className="section-heading-row">
                <div>
                  <h2>Recent Transactions</h2>
                  <p>Your latest account activities</p>
                </div>
                <button className="quick-action-button" type="button" onClick={() => navigate('/history')}>
                  View All Transactions
                </button>
              </div>
              <div className="transaction-table-wrap">
                <table className="transaction-table">
                  <thead>
                    <tr><th>Type</th><th>Amount</th><th>Status</th><th>Date</th></tr>
                  </thead>
                  <tbody>
                    {transactions.map((transaction, idx) => (
                      <tr key={idx}>
                        <td>
                          {transaction.type === 'DEPOSIT' && 'Deposit'}
                          {transaction.type === 'WITHDRAW' && 'Withdraw'}
                          {transaction.type === 'TRANSFER_OUT' && 'Transfer Out'}
                          {transaction.type === 'TRANSFER_IN' && 'Transfer In'}
                        </td>
                        <td>₹{transaction.amount.toLocaleString()}</td>
                        <td><span className={`transaction-status${transaction.status === 'SUCCESS' ? ' is-success' : ''}`}>{transaction.status}</span></td>
                        <td>{new Date(transaction.createdAt).toLocaleDateString()}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            </section>
          )}
        </>
      )}
    </div>
  );
};

export default Dashboard;

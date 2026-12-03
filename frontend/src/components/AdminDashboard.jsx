import { Fragment, useEffect, useState } from 'react';
import { Link, useLocation } from 'react-router-dom';
import { accountAPI, adminAPI } from '../services/api';
import Loader from './Loader';

const viewDetails = {
  '/admin': {
    title: 'Overview',
    description: 'A clear view of BankHub activity and account health.',
  },
  '/admin/users': {
    title: 'Users',
    description: 'Review registered users and their account status.',
  },
  '/admin/accounts': {
    title: 'Accounts',
    description: 'Monitor account balances and operating status.',
  },
  '/admin/transactions': {
    title: 'Transactions',
    description: 'Review recent system-wide transaction activity.',
  },
  '/admin/audit': {
    title: 'Audit / Anomaly Logs',
    description: 'Investigate transactions flagged for administrator review.',
  },
};

const formatINR = (amount) => new Intl.NumberFormat('en-IN', {
  style: 'currency',
  currency: 'INR',
  maximumFractionDigits: 2,
}).format(Number(amount) || 0);

const formatDate = (value) => value ? new Date(value).toLocaleString() : '—';

const StatusPill = ({ value, positive = false }) => {
  const normalized = String(value || '').toUpperCase();
  const tone = positive || ['ACTIVE', 'SUCCESS', 'COMPLETED', 'APPROVED'].includes(normalized)
    ? 'positive'
    : ['PENDING', 'PENDING_REVIEW', 'MEDIUM'].includes(normalized)
      ? 'warning'
      : ['FAILED', 'CLOSED', 'FROZEN', 'HIGH', 'INACTIVE'].includes(normalized)
        ? 'danger'
        : 'neutral';

  return <span className={`admin-pill admin-pill-${tone}`}>{value || 'Unknown'}</span>;
};

const AdminDashboard = () => {
  const { pathname } = useLocation();
  const activeView = viewDetails[pathname] ? pathname : '/admin';
  const [stats, setStats] = useState({});
  const [users, setUsers] = useState([]);
  const [accounts, setAccounts] = useState([]);
  const [transactions, setTransactions] = useState([]);
  const [anomalyQueue, setAnomalyQueue] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [anomalyError, setAnomalyError] = useState('');
  const [accountActionError, setAccountActionError] = useState('');
  const [accountActionLoadingId, setAccountActionLoadingId] = useState(null);

  useEffect(() => {
    let active = true;

    const fetchDashboardData = async () => {
      try {
        const [statsResponse, usersResponse, accountsResponse, transactionsResponse] = await Promise.all([
          adminAPI.getStatistics(),
          adminAPI.getAllUsers(),
          accountAPI.getAllAccounts(0, 20),
          adminAPI.getAllTransactions(0, 20),
        ]);

        if (!active) return;
        setStats(statsResponse.data);
        setUsers(usersResponse.data);
        setAccounts(accountsResponse.data.content || []);
        setTransactions(transactionsResponse.data.content || []);
      } catch (requestError) {
        if (!active) return;
        setError('Failed to load administrator data. Please try again.');
        console.error('Admin data request failed:', requestError);
      }

      try {
        const anomalyResponse = await adminAPI.getAnomalyQueue();
        if (active) setAnomalyQueue(anomalyResponse.data);
      } catch (requestError) {
        if (!active) return;
        setAnomalyError('Anomaly logs could not be loaded.');
        console.error('Admin anomaly request failed:', requestError);
      } finally {
        if (active) setLoading(false);
      }
    };

    fetchDashboardData();
    return () => {
      active = false;
    };
  }, []);

  const details = viewDetails[activeView];

  const updateAnomaly = (updatedAnomaly) => {
    setAnomalyQueue((current) => current.map((item) => (
      item.transactionId === updatedAnomaly.transactionId ? updatedAnomaly : item
    )));
  };

  const toggleAccountStatus = async (account) => {
    const status = account.accountStatus === 'FROZEN' ? 'ACTIVE' : 'FROZEN';
    setAccountActionLoadingId(account.accountNumber);
    setAccountActionError('');
    try {
      const response = await accountAPI.updateAccountStatus(account.accountNumber, status);
      setAccounts((current) => current.map((item) => (
        item.accountNumber === response.data.accountNumber ? response.data : item
      )));
    } catch (requestError) {
      setAccountActionError('Account status could not be updated. Please try again.');
      console.error('Admin account status update failed:', requestError);
    } finally {
      setAccountActionLoadingId(null);
    }
  };

  if (loading) {
    return <Loader message="Loading administrator data..." />;
  }

  return (
    <section className="admin-page">
      <div className="admin-page-heading">
        <div>
          <p className="admin-eyebrow">SECURE OPERATIONS</p>
          <h1>{details.title}</h1>
          <p>{details.description}</p>
        </div>
        {activeView === '/admin' && (
          <Link className="admin-button admin-button-primary" to="/admin/audit">
            Review anomaly queue
          </Link>
        )}
      </div>

      {error && <div className="admin-alert" role="alert">{error}</div>}

      {!error && activeView === '/admin' && (
        <>
          <div className="admin-kpi-grid">
            <article className="admin-kpi-card">
              <span>Total users</span>
              <strong>{stats.totalUsers ?? 0}</strong>
              <small>Registered profiles</small>
            </article>
            <article className="admin-kpi-card">
              <span>Total accounts</span>
              <strong>{stats.totalAccounts ?? 0}</strong>
              <small>All account records</small>
            </article>
            <article className="admin-kpi-card">
              <span>Active accounts</span>
              <strong>{stats.activeAccounts ?? 0}</strong>
              <small>Currently operational</small>
            </article>
            <article className="admin-kpi-card">
              <span>Active balance</span>
              <strong className="admin-amount">{formatINR(stats.totalActiveBalance)}</strong>
              <small>Across active accounts</small>
            </article>
          </div>
          <section className="admin-panel">
            <div className="admin-panel-heading">
              <div>
                <h2>Transaction attention queue</h2>
                <p>Recent activity flagged for review</p>
              </div>
              <Link className="admin-text-link" to="/admin/audit">View logs</Link>
            </div>
            {anomalyError ? <div className="admin-inline-error">{anomalyError}</div> : (
              <AnomalyTable items={anomalyQueue.slice(0, 4)} onUpdated={updateAnomaly} />
            )}
          </section>
        </>
      )}

      {!error && activeView === '/admin/users' && (
        <section className="admin-panel">
          <div className="admin-panel-heading">
            <div>
              <h2>Registered users</h2>
              <p>{users.length} user records</p>
            </div>
          </div>
          <div className="admin-table-scroll">
            <table className="admin-table">
              <thead>
                <tr>
                  <th>Name</th><th>Email</th><th>Phone</th><th>Role</th><th>Status</th>
                </tr>
              </thead>
              <tbody>
                {users.map((user) => (
                  <tr key={user.id}>
                    <td>{user.firstName} {user.lastName}</td>
                    <td>{user.email}</td>
                    <td>{user.phoneNumber || '—'}</td>
                    <td><StatusPill value={user.role} /></td>
                    <td><StatusPill value={user.enabled ? 'ACTIVE' : 'INACTIVE'} /></td>
                  </tr>
                ))}
              </tbody>
            </table>
            {users.length === 0 && <p className="admin-empty">No users found.</p>}
          </div>
        </section>
      )}

      {!error && activeView === '/admin/accounts' && (
        <section className="admin-panel">
          <div className="admin-panel-heading">
            <div>
              <h2>Bank accounts</h2>
              <p>{accounts.length} accounts on this page</p>
            </div>
          </div>
          <div className="admin-table-scroll">
            <table className="admin-table">
              <thead>
                <tr>
                  <th>Account</th><th>Holder</th><th>Balance</th><th>Status</th><th>Created</th>
                  <th>Action</th>
                </tr>
              </thead>
              <tbody>
                {accounts.map((account) => (
                  <tr key={account.accountNumber}>
                    <td>#{account.accountNumber}</td>
                    <td>{account.accountHolderName}</td>
                    <td className="admin-amount">{formatINR(account.balance)}</td>
                    <td><StatusPill value={account.accountStatus} /></td>
                    <td>{formatDate(account.createdAt)}</td>
                    <td>
                      {account.accountStatus === 'CLOSED' ? (
                        <span className="admin-brief-note">Closed</span>
                      ) : (
                        <button
                          className={`admin-action-button ${account.accountStatus === 'FROZEN' ? 'admin-action-approve' : 'admin-action-freeze'}`}
                          type="button"
                          disabled={accountActionLoadingId === account.accountNumber}
                          onClick={() => toggleAccountStatus(account)}
                        >
                          {accountActionLoadingId === account.accountNumber
                            ? 'Updating…'
                            : account.accountStatus === 'FROZEN' ? 'Unfreeze' : 'Freeze'}
                        </button>
                      )}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
            {accounts.length === 0 && <p className="admin-empty">No accounts found.</p>}
          </div>
          {accountActionError && <div className="admin-inline-error" role="alert">{accountActionError}</div>}
        </section>
      )}

      {!error && activeView === '/admin/transactions' && (
        <section className="admin-panel">
          <div className="admin-panel-heading">
            <div>
              <h2>Recent transactions</h2>
              <p>{transactions.length} transactions on this page</p>
            </div>
          </div>
          <div className="admin-table-scroll">
            <table className="admin-table">
              <thead>
                <tr>
                  <th>Reference</th><th>From</th><th>To</th><th>Type</th><th>Amount</th><th>Status</th><th>Date</th>
                </tr>
              </thead>
              <tbody>
                {transactions.map((transaction) => (
                  <tr key={transaction.id}>
                    <td>{transaction.transactionRef}</td>
                    <td>{transaction.fromAccountNumber ? `#${transaction.fromAccountNumber}` : '—'}</td>
                    <td>{transaction.toAccountNumber ? `#${transaction.toAccountNumber}` : '—'}</td>
                    <td>{transaction.type}</td>
                    <td className="admin-amount">{formatINR(transaction.amount)}</td>
                    <td><StatusPill value={transaction.status} /></td>
                    <td>{formatDate(transaction.createdAt)}</td>
                  </tr>
                ))}
              </tbody>
            </table>
            {transactions.length === 0 && <p className="admin-empty">No transactions found.</p>}
          </div>
        </section>
      )}

      {!error && activeView === '/admin/audit' && (
        <section className="admin-panel">
          <div className="admin-panel-heading">
            <div>
              <h2>Anomaly review queue</h2>
              <p>Explainable risk items requiring administrator attention</p>
            </div>
          </div>
          {anomalyError ? <div className="admin-inline-error">{anomalyError}</div> : (
            <AnomalyTable items={anomalyQueue} onUpdated={updateAnomaly} />
          )}
        </section>
      )}
    </section>
  );
};

const AnomalyTable = ({ items, onUpdated }) => {
  const [busyActionIds, setBusyActionIds] = useState(() => new Set());
  const [loadingBriefIds, setLoadingBriefIds] = useState(() => new Set());
  const [expandedBriefIds, setExpandedBriefIds] = useState(() => new Set());
  const [briefs, setBriefs] = useState({});
  const [briefErrors, setBriefErrors] = useState({});
  const [actionError, setActionError] = useState('');

  const updateIdSet = (setState, id, include) => {
    setState((current) => {
      const next = new Set(current);
      if (include) next.add(id);
      else next.delete(id);
      return next;
    });
  };

  const resolveAnomaly = async (item, action) => {
    const id = item.transactionId;
    if (busyActionIds.has(id)) return;
    updateIdSet(setBusyActionIds, id, true);
    setActionError('');
    try {
      const request = action === 'approve'
        ? adminAPI.approveAnomaly(id)
        : adminAPI.freezeAnomaly(id);
      const response = await request;
      onUpdated(response.data);
    } catch (requestError) {
      setActionError('Anomaly action could not be completed. Please try again.');
      console.error('Admin anomaly action failed:', requestError);
    } finally {
      updateIdSet(setBusyActionIds, id, false);
    }
  };

  const loadCaseBrief = async (item) => {
    const id = item.transactionId;
    if (loadingBriefIds.has(id) || briefs[id]) return;
    updateIdSet(setExpandedBriefIds, id, true);
    updateIdSet(setLoadingBriefIds, id, true);
    setBriefErrors((current) => ({ ...current, [id]: '' }));
    try {
      const response = await adminAPI.getAnomalyCaseBrief(id);
      setBriefs((current) => ({ ...current, [id]: response.data }));
    } catch (requestError) {
      setBriefErrors((current) => ({
        ...current,
        [id]: 'Case brief could not be generated. Please try again.',
      }));
      console.error('Admin case brief request failed:', requestError);
    } finally {
      updateIdSet(setLoadingBriefIds, id, false);
    }
  };

  const toggleCaseBrief = (item) => {
    const id = item.transactionId;
    if (expandedBriefIds.has(id)) {
      updateIdSet(setExpandedBriefIds, id, false);
      return;
    }

    updateIdSet(setExpandedBriefIds, id, true);
    if (!briefs[id]) loadCaseBrief(item);
  };

  return (
    <>
      {actionError && <div className="admin-inline-error" role="alert">{actionError}</div>}
      <div className="admin-table-scroll">
        <table className="admin-table">
          <thead>
            <tr>
              <th>Priority</th><th>Account</th><th>Risk score</th><th>Reason</th>
              <th>Contributing factors</th><th>Status</th><th>Actions</th>
            </tr>
          </thead>
          <tbody>
            {items.map((item) => {
              const isActionBusy = busyActionIds.has(item.transactionId);
              const isBriefLoading = loadingBriefIds.has(item.transactionId);
              const isExpanded = expandedBriefIds.has(item.transactionId);
              return (
                <Fragment key={item.transactionId}>
                  <tr>
                    <td><StatusPill value={item.priority} /></td>
                    <td>{item.accountReference}</td>
                    <td className="admin-tabular">{item.riskScore}/100</td>
                    <td>{item.reason}</td>
                    <td>{item.factors?.join(' · ') || '—'}</td>
                    <td><StatusPill value={item.resolutionStatus} /></td>
                    <td>
                      <div className="admin-action-group">
                        {item.resolutionStatus === 'PENDING_REVIEW' && (
                          <>
                            <button
                              className="admin-action-button admin-action-approve"
                              type="button"
                              disabled={isActionBusy}
                              onClick={() => resolveAnomaly(item, 'approve')}
                            >
                              Approve
                            </button>
                            <button
                              className="admin-action-button admin-action-freeze"
                              type="button"
                              disabled={isActionBusy}
                              onClick={() => resolveAnomaly(item, 'freeze')}
                            >
                              Freeze Account
                            </button>
                          </>
                        )}
                        {item.priority === 'HIGH' && (
                          <button
                            className="admin-action-button admin-action-brief"
                            type="button"
                            aria-expanded={isExpanded}
                            aria-controls={`case-brief-${item.transactionId}`}
                            aria-busy={isBriefLoading}
                            onClick={() => toggleCaseBrief(item)}
                          >
                            Case Brief
                          </button>
                        )}
                      </div>
                    </td>
                  </tr>
                  {isExpanded && (
                    <tr className="admin-case-brief-row">
                      <td colSpan={7}>
                        <section
                          className="admin-case-brief"
                          id={`case-brief-${item.transactionId}`}
                          aria-live="polite"
                        >
                          <h3>AI Case Brief</h3>
                          {briefErrors[item.transactionId] && (
                            <>
                              <p className="admin-inline-error" role="alert">
                                {briefErrors[item.transactionId]}
                              </p>
                              <button
                                className="admin-action-button admin-action-brief"
                                type="button"
                                onClick={() => loadCaseBrief(item)}
                              >
                                Retry
                              </button>
                            </>
                          )}
                          {briefs[item.transactionId] && (
                            <>
                              <p>{briefs[item.transactionId].summary}</p>
                              <p>
                                Recommended action:{' '}
                                <strong>{briefs[item.transactionId].recommendedAction}</strong>
                                {briefs[item.transactionId].fallback && (
                                  <span className="admin-brief-note"> · Deterministic fallback</span>
                                )}
                              </p>
                            </>
                          )}
                          {isBriefLoading && <p className="admin-brief-note">Preparing case brief…</p>}
                        </section>
                      </td>
                    </tr>
                  )}
                </Fragment>
              );
            })}
          </tbody>
        </table>
        {items.length === 0 && <p className="admin-empty">No risk items require review.</p>}
      </div>
    </>
  );
};

export default AdminDashboard;

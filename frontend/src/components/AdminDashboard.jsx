import { useEffect, useState } from 'react';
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
  const tone = positive || ['ACTIVE', 'SUCCESS', 'COMPLETED'].includes(normalized)
    ? 'positive'
    : ['FROZEN', 'PENDING', 'MEDIUM'].includes(normalized)
      ? 'warning'
      : ['FAILED', 'CLOSED', 'HIGH', 'INACTIVE'].includes(normalized)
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
              <AnomalyTable items={anomalyQueue.slice(0, 4)} />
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
                  </tr>
                ))}
              </tbody>
            </table>
            {accounts.length === 0 && <p className="admin-empty">No accounts found.</p>}
          </div>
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
            <AnomalyTable items={anomalyQueue} />
          )}
        </section>
      )}
    </section>
  );
};

const AnomalyTable = ({ items }) => (
  <div className="admin-table-scroll">
    <table className="admin-table">
      <thead>
        <tr><th>Priority</th><th>Account</th><th>Risk score</th><th>Reason</th><th>Contributing factors</th></tr>
      </thead>
      <tbody>
        {items.map((item) => (
          <tr key={`${item.accountReference}-${item.riskScore}`}>
            <td><StatusPill value={item.priority} /></td>
            <td>{item.accountReference}</td>
            <td className="admin-tabular">{item.riskScore}/100</td>
            <td>{item.reason}</td>
            <td>{item.factors?.join(' · ') || '—'}</td>
          </tr>
        ))}
      </tbody>
    </table>
    {items.length === 0 && <p className="admin-empty">No risk items require review.</p>}
  </div>
);

export default AdminDashboard;

import { useEffect, useMemo, useState } from 'react';
import { useAuth } from '../context/AuthContext';
import { accountAPI, transactionAPI } from '../services/api';
import Loader from './Loader';
import '../styles/AccountPages.css';

const PAGE_SIZE_OPTIONS = [5, 10, 20];
const SCOPE_OPTIONS = [
  { value: 'all', label: 'All Scopes' },
  { value: 'incoming', label: 'Incoming' },
  { value: 'outgoing', label: 'Outgoing' }
];
const TYPE_OPTIONS = [
  { value: 'all', label: 'All Types' },
  { value: 'DEPOSIT', label: 'Deposit' },
  { value: 'WITHDRAW', label: 'Withdraw' },
  { value: 'TRANSFER_OUT', label: 'Transfer Out' },
  { value: 'TRANSFER_IN', label: 'Transfer In' }
];

const TransactionHistory = () => {
  const { user } = useAuth();
  const [accounts, setAccounts] = useState([]);
  const [selectedAccount, setSelectedAccount] = useState('');
  const [scope, setScope] = useState('all');
  const [typeFilter, setTypeFilter] = useState('all');
  const [searchTerm, setSearchTerm] = useState('');
  const [page, setPage] = useState(0);
  const [size, setSize] = useState(10);
  const [pageData, setPageData] = useState({
    content: [],
    totalPages: 0,
    totalElements: 0,
    number: 0,
    size: 10,
    first: true,
    last: true
  });
  const [loading, setLoading] = useState(false);
  const [accountsLoading, setAccountsLoading] = useState(true);
  const [error, setError] = useState('');

  const fetchTransactions = async () => {
    if (!selectedAccount) {
      setPageData({
        content: [],
        totalPages: 0,
        totalElements: 0,
        number: 0,
        size,
        first: true,
        last: true
      });
      return;
    }

    try {
      setLoading(true);
      setError('');

      let result;
      if (scope === 'incoming') {
        result = await transactionAPI.getIncomingTransactions(selectedAccount, page, size);
      } else if (scope === 'outgoing') {
        result = await transactionAPI.getOutgoingTransactions(selectedAccount, page, size);
      } else {
        result = await transactionAPI.getTransactions(selectedAccount, page, size);
      }

      setPageData(result.data);
    } catch (err) {
      setError(err.response?.data?.message || 'Failed to load transaction history');
      setPageData({
        content: [],
        totalPages: 0,
        totalElements: 0,
        number: 0,
        size,
        first: true,
        last: true
      });
    } finally {
      setLoading(false);
    }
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
        if (userAccounts.length > 0) {
          setSelectedAccount(String(userAccounts[0].accountNumber));
        }
      } catch (err) {
        setError(err.response?.data?.message || 'Failed to load your accounts');
      } finally {
        setAccountsLoading(false);
      }
    };

    loadAccounts();
  }, [user?.id]);

  useEffect(() => {
    const loadTransactions = async () => {
      if (!selectedAccount) {
        setPageData({
          content: [],
          totalPages: 0,
          totalElements: 0,
          number: 0,
          size,
          first: true,
          last: true
        });
        return;
      }

      try {
        setLoading(true);
        setError('');

        let result;
        if (scope === 'incoming') {
          result = await transactionAPI.getIncomingTransactions(selectedAccount, page, size);
        } else if (scope === 'outgoing') {
          result = await transactionAPI.getOutgoingTransactions(selectedAccount, page, size);
        } else {
          result = await transactionAPI.getTransactions(selectedAccount, page, size);
        }

        setPageData(result.data);
      } catch (err) {
        setError(err.response?.data?.message || 'Failed to load transaction history');
        setPageData({
          content: [],
          totalPages: 0,
          totalElements: 0,
          number: 0,
          size,
          first: true,
          last: true
        });
      } finally {
        setLoading(false);
      }
    };

    loadTransactions();
  }, [selectedAccount, scope, page, size]);

  const handleAccountChange = (event) => {
    setSelectedAccount(event.target.value);
    setPage(0);
  };

  const handleScopeChange = (event) => {
    setScope(event.target.value);
    setPage(0);
  };

  const filteredTransactions = useMemo(() => {
    const query = searchTerm.trim().toLowerCase();

    return (pageData.content || []).filter(transaction => {
      if (typeFilter !== 'all' && transaction.type !== typeFilter) {
        return false;
      }

      if (!query) {
        return true;
      }

      const searchableValues = [
        transaction.transactionRef,
        transaction.description,
        transaction.type,
        transaction.status,
        transaction.fromAccountNumber,
        transaction.toAccountNumber
      ]
        .filter(Boolean)
        .join(' ')
        .toLowerCase();

      return searchableValues.includes(query);
    });
  }, [pageData.content, searchTerm, typeFilter]);

  const resetFilters = () => {
    setScope('all');
    setTypeFilter('all');
    setSearchTerm('');
    setPage(0);
    if (accounts.length > 0) {
      setSelectedAccount(String(accounts[0].accountNumber));
    }
  };

  const canGoBack = pageData.number > 0;
  const canGoForward = !pageData.last && pageData.totalPages > 0;

  return (
    <div className="ledger-page">
      <header className="ledger-page-header">
        <h1>Transaction History</h1>
        <p>Auditable ledger of all deposits, withdrawals, and transfers</p>
      </header>

      {error && <div className="ledger-alert" role="alert">{error}</div>}

      <section className="ledger-filter-bar" aria-label="Transaction filters">
        <div className="ledger-filter-field">
          <label htmlFor="account">Account</label>
          <select
            id="account"
            value={selectedAccount}
            onChange={handleAccountChange}
            disabled={accountsLoading || accounts.length === 0}
          >
            <option value="">Choose an account</option>
            {accounts.map(account => (
              <option key={account.accountNumber} value={account.accountNumber}>
                ACC-{account.accountNumber} — {account.accountHolderName}
              </option>
            ))}
          </select>
        </div>

        <div className="ledger-filter-field">
          <label htmlFor="scope">Transaction Scope</label>
          <select id="scope" value={scope} onChange={handleScopeChange} disabled={loading || !selectedAccount}>
            {SCOPE_OPTIONS.map(option => (
              <option key={option.value} value={option.value}>{option.label}</option>
            ))}
          </select>
        </div>

        <div className="ledger-filter-field">
          <label htmlFor="typeFilter">Transaction Type</label>
          <select
            id="typeFilter"
            value={typeFilter}
            onChange={(event) => setTypeFilter(event.target.value)}
            disabled={loading || !selectedAccount}
          >
            {TYPE_OPTIONS.map(option => (
              <option key={option.value} value={option.value}>{option.label}</option>
            ))}
          </select>
        </div>

        <div className="ledger-filter-field ledger-search-field">
          <label htmlFor="searchTerm">Search</label>
          <input
            type="text"
            id="searchTerm"
            placeholder="Search transactions..."
            value={searchTerm}
            onChange={(event) => setSearchTerm(event.target.value)}
            disabled={loading || !selectedAccount}
          />
        </div>

        <div className="ledger-filter-actions">
          <button type="button" className="ledger-secondary-button" onClick={fetchTransactions} disabled={loading || !selectedAccount}>
            {loading ? 'Loading...' : 'Refresh'}
          </button>
          <button type="button" className="ledger-secondary-button" onClick={resetFilters} disabled={loading || accounts.length === 0}>
            Reset
          </button>
        </div>
      </section>

      <section className="ledger-table-card" aria-label="Transaction records">
        {loading ? (
          <div className="ledger-empty-state"><Loader message="Loading transaction history..." /></div>
        ) : filteredTransactions.length > 0 ? (
          <div className="ledger-table-scroll">
            <table className="ledger-table">
              <thead>
                <tr>
                  <th>Date</th>
                  <th>Type</th>
                  <th>Account</th>
                  <th>Reference</th>
                  <th className="ledger-align-right">Amount</th>
                  <th className="ledger-align-right">Status</th>
                </tr>
              </thead>
              <tbody>
                {filteredTransactions.map(transaction => {
                  const credit = transaction.type === 'DEPOSIT' || transaction.type === 'TRANSFER_IN';
                  const typeLabel = transaction.type === 'TRANSFER_IN' || transaction.type === 'TRANSFER_OUT'
                    ? 'TRANSFER'
                    : transaction.type === 'WITHDRAW'
                      ? 'WITHDRAWAL'
                      : transaction.type || 'UNKNOWN';
                  const accountNumber = String(transaction.fromAccountNumber) === String(selectedAccount)
                    ? transaction.fromAccountNumber
                    : transaction.toAccountNumber || transaction.fromAccountNumber || selectedAccount;
                  const statusLabel = transaction.status === 'SUCCESS'
                    ? 'COMPLETED'
                    : transaction.status || 'UNKNOWN';

                  return (
                    <tr key={transaction.transactionRef || transaction.id}>
                      <td className="ledger-date">
                        {transaction.createdAt ? new Date(transaction.createdAt).toLocaleString() : '—'}
                      </td>
                      <td><span className="ledger-type">{typeLabel}</span></td>
                      <td className="ledger-mono">ACC-{accountNumber}</td>
                      <td className="ledger-reference" title={transaction.transactionRef || ''}>
                        {transaction.description || transaction.transactionRef || '—'}
                      </td>
                      <td className={`ledger-amount ledger-align-right${credit ? ' ledger-credit' : ''}`}>
                        {credit ? '+' : '-'}₹{Number(transaction.amount || 0).toLocaleString('en-IN', { maximumFractionDigits: 2 })}
                      </td>
                      <td className="ledger-align-right">
                        <span className={`ledger-status${transaction.status === 'SUCCESS' ? ' ledger-status-success' : ''}`}>
                          {statusLabel}
                        </span>
                      </td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>
        ) : (
          <div className="ledger-empty-state">
            {accountsLoading ? (
              <Loader message="Loading your accounts..." />
            ) : (
              <p>No transactions found matching your filters</p>
            )}
          </div>
        )}
      </section>

      <nav className="ledger-pagination" aria-label="Transaction history pagination">
        <div className="ledger-page-summary">
          <span>Page {pageData.number + 1} of {pageData.totalPages || 1}</span>
          <span>{pageData.totalElements} total transactions</span>
        </div>
        <div className="ledger-pagination-controls">
          <label className="ledger-page-size">
            Rows
            <select value={size} onChange={(event) => { setSize(Number(event.target.value)); setPage(0); }} disabled={loading}>
              {PAGE_SIZE_OPTIONS.map(option => <option key={option} value={option}>{option}</option>)}
            </select>
          </label>
          <button type="button" className="ledger-secondary-button" onClick={() => setPage(0)} disabled={!canGoBack || loading}>
            First
          </button>
          <button type="button" className="ledger-secondary-button" onClick={() => setPage(prev => Math.max(prev - 1, 0))} disabled={!canGoBack || loading}>
            Previous
          </button>
          <button type="button" className="ledger-secondary-button" onClick={() => setPage(prev => prev + 1)} disabled={!canGoForward || loading}>
            Next
          </button>
          <button type="button" className="ledger-secondary-button" onClick={() => setPage(Math.max((pageData.totalPages || 1) - 1, 0))} disabled={!canGoForward || loading}>
            Last
          </button>
        </div>
      </nav>
    </div>
  );
};

export default TransactionHistory;

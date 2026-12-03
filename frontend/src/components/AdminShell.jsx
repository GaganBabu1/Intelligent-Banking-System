import { Link, useLocation, useNavigate } from 'react-router-dom';
import { useAuth } from '../context/AuthContext';
import Brand from './Brand';
import '../styles/Admin.css';

const adminNavigation = [
  { label: 'Overview', path: '/admin' },
  { label: 'Users', path: '/admin/users' },
  { label: 'Accounts', path: '/admin/accounts' },
  { label: 'Transactions', path: '/admin/transactions' },
  { label: 'Audit / Anomaly Logs', path: '/admin/audit' },
];

const AdminShell = ({ children }) => {
  const location = useLocation();
  const navigate = useNavigate();
  const { user, logout } = useAuth();

  const handleLogout = () => {
    logout();
    navigate('/login');
  };

  return (
    <div className="admin-shell">
      <aside className="admin-sidebar">
        <Link className="admin-brand" to="/admin" aria-label="BankHub admin overview">
          <Brand />
        </Link>

        <div className="admin-sidebar-label">ADMINISTRATION</div>
        <nav className="admin-navigation" aria-label="Admin navigation">
          {adminNavigation.map(({ label, path }) => (
            <Link
              key={path}
              to={path}
              className={`admin-navigation-link${location.pathname === path ? ' is-active' : ''}`}
              aria-current={location.pathname === path ? 'page' : undefined}
            >
              {label}
            </Link>
          ))}
        </nav>

        <div className="admin-logout-strip">
          <div className="admin-user">
            <span className="admin-user-avatar">{user?.firstName?.[0] || 'A'}</span>
            <span className="admin-user-details">
              <strong>{user?.firstName} {user?.lastName}</strong>
              <span>Administrator</span>
            </span>
          </div>
          <button className="admin-logout-button" type="button" onClick={handleLogout}>
            Logout
          </button>
        </div>
      </aside>

      <main className="admin-main">
        <header className="admin-topbar">
          <div>
            <p className="admin-eyebrow">BANKHUB / PRIVATE</p>
            <span>Administration</span>
          </div>
          <span className="admin-role-pill">ADMIN</span>
        </header>
        <div className="admin-content">{children}</div>
      </main>
    </div>
  );
};

export default AdminShell;

import { Link, useLocation, useNavigate } from 'react-router-dom';
import { useAuth } from '../context/AuthContext';
import { useState } from 'react';
import Brand from './Brand';
import AdminShell from './AdminShell';

const Layout = ({ children }) => {
  const location = useLocation();
  const navigate = useNavigate();
  const { user, isAuthenticated, logout } = useAuth();
  const [showUserMenu, setShowUserMenu] = useState(false);
  const [isMobileSidebarOpen, setIsMobileSidebarOpen] = useState(false);

  const isActive = (path) => location.pathname === path
    || (path === '/accounts' && location.pathname === '/create-account');

  const handleLogout = () => {
    logout();
    navigate('/login');
  };

  const closeMobileSidebar = () => setIsMobileSidebarOpen(false);

  // Don't show layout on auth pages
  if (!isAuthenticated || ['/login', '/register', '/welcome'].includes(location.pathname)) {
    return children;
  }

  const isAdmin = user?.role === 'ADMIN';

  if (isAdmin && location.pathname.startsWith('/admin')) {
    return <AdminShell>{children}</AdminShell>;
  }

  return (
    <div className="app-container">
      {isMobileSidebarOpen && (
        <button
          className="app-backdrop"
          type="button"
          aria-label="Close navigation menu"
          onClick={closeMobileSidebar}
        />
      )}
      <aside className={`sidebar${isMobileSidebarOpen ? ' sidebar-open' : ''}`}>
        <div className="sidebar-brand">
          <Link className="sidebar-brand-link" to="/" onClick={closeMobileSidebar}>
            <Brand />
          </Link>
        </div>
        
        <nav>
          <ul className="sidebar-menu">
            <li>
              <Link 
                to="/" 
                className={isActive('/') ? 'active' : ''}
                onClick={closeMobileSidebar}
              >
                Dashboard
              </Link>
            </li>
            <li>
              <Link 
                to="/accounts" 
                className={isActive('/accounts') ? 'active' : ''}
                onClick={closeMobileSidebar}
              >
                Accounts
              </Link>
            </li>
            <li>
              <Link 
                to="/deposit" 
                className={isActive('/deposit') ? 'active' : ''}
                onClick={closeMobileSidebar}
              >
                Deposit
              </Link>
            </li>
            <li>
              <Link 
                to="/withdraw" 
                className={isActive('/withdraw') ? 'active' : ''}
                onClick={closeMobileSidebar}
              >
                Withdraw
              </Link>
            </li>
            <li>
              <Link 
                to="/transfer" 
                className={isActive('/transfer') ? 'active' : ''}
                onClick={closeMobileSidebar}
              >
                Transfer
              </Link>
            </li>
            <li>
              <Link 
                to="/history" 
                className={isActive('/history') ? 'active' : ''}
                onClick={closeMobileSidebar}
              >
                History
              </Link>
            </li>
            <li>
              <Link 
                to="/profile" 
                className={isActive('/profile') ? 'active' : ''}
                onClick={closeMobileSidebar}
              >
                Profile
              </Link>
            </li>
            {isAdmin && (
              <>
                <li className="divider"></li>
                <li className="menu-label">Admin</li>
                <li>
                  <Link 
                    to="/admin" 
                    className={isActive('/admin') ? 'active' : ''}
                    onClick={closeMobileSidebar}
                  >
                    Dashboard
                  </Link>
                </li>
                <li>
                  <Link 
                    to="/admin/users" 
                    className={isActive('/admin/users') ? 'active' : ''}
                    onClick={closeMobileSidebar}
                  >
                    Users
                  </Link>
                </li>
                <li>
                  <Link 
                    to="/admin/accounts" 
                    className={isActive('/admin/accounts') ? 'active' : ''}
                    onClick={closeMobileSidebar}
                  >
                    Accounts
                  </Link>
                </li>
              </>
            )}
          </ul>
        </nav>

        <div className="sidebar-footer">
          <p className="sidebar-user-name">{user?.firstName} {user?.lastName}</p>
          <button className="sidebar-logout" type="button" onClick={handleLogout}>Logout</button>
        </div>
      </aside>

      <main className="main-content">
        <header className="header">
          <div className="header-left">
            <button
              className="mobile-menu-toggle"
              type="button"
              aria-label={isMobileSidebarOpen ? 'Close navigation menu' : 'Open navigation menu'}
              aria-expanded={isMobileSidebarOpen}
              onClick={() => setIsMobileSidebarOpen((open) => !open)}
            >
              <span />
              <span />
              <span />
            </button>
          </div>
          
          <div className="header-right">
            <div className="header-info">
              <span>⏰ {new Date().toLocaleTimeString()}</span>
            </div>
            
            <div className="user-menu">
              <button 
                className="user-menu-btn"
                onClick={() => setShowUserMenu(!showUserMenu)}
              >
                <div className="user-avatar-sm">{user?.firstName?.[0]}</div>
                <span>{user?.firstName}</span>
              </button>
              
              {showUserMenu && (
                <div className="user-dropdown">
                  <Link to="/profile" onClick={() => setShowUserMenu(false)}>Profile</Link>
                  <Link to="/profile?edit=true" onClick={() => setShowUserMenu(false)}>Edit Profile</Link>
                  <hr />
                  <button onClick={handleLogout}>Logout</button>
                </div>
              )}
            </div>
          </div>
        </header>

        <div className="page-content">
          {children}
        </div>
      </main>
    </div>
  );
};

export default Layout;

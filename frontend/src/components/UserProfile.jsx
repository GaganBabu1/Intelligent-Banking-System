import { useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { useAuth } from '../context/AuthContext';
import { useNotification } from '../context/NotificationContext';
import { userAPI } from '../services/api';
import '../styles/AccountPages.css';

const formatMemberSince = (value) => {
  if (!value) return '—';
  return new Date(value).toLocaleDateString('en-IN', { month: 'short', year: 'numeric' });
};

const UserProfile = () => {
  const navigate = useNavigate();
  const { user, updateUser } = useAuth();
  const { showSuccess, showInfo } = useNotification();
  const [profile, setProfile] = useState(null);
  const [formData, setFormData] = useState(() => ({
    firstName: user?.firstName || '',
    lastName: user?.lastName || '',
    email: user?.email || '',
    phoneNumber: user?.phoneNumber || '',
    address: user?.address || '',
  }));
  const [loading, setLoading] = useState(true);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState('');

  const userId = user?.id;

  useEffect(() => {
    const loadProfile = async () => {
      if (!userId) {
        setError('Your session does not include a user ID. Please sign in again.');
        setLoading(false);
        return;
      }

      try {
        setError('');
        const response = await userAPI.getProfile(userId);
        const data = response.data || {};
        setProfile(data);
        setFormData({
          firstName: data.firstName || '',
          lastName: data.lastName || '',
          email: data.email || '',
          phoneNumber: data.phoneNumber || '',
          address: data.address || '',
        });
      } catch (err) {
        setError(err.response?.data?.message || 'Failed to load profile');
      } finally {
        setLoading(false);
      }
    };

    loadProfile();
  }, [userId]);

  const handleChange = (event) => {
    const { name, value } = event.target;
    setFormData(prev => ({
      ...prev,
      [name]: value,
    }));
  };

  const validateForm = () => {
    if (!formData.firstName.trim()) {
      setError('First name is required');
      return false;
    }

    if (!formData.lastName.trim()) {
      setError('Last name is required');
      return false;
    }

    if (!formData.phoneNumber.trim()) {
      setError('Phone number is required');
      return false;
    }

    return true;
  };

  const handleSave = async (event) => {
    event.preventDefault();
    setError('');

    if (!validateForm()) {
      return;
    }

    try {
      setSaving(true);
      const response = await userAPI.updateProfile(userId, {
        firstName: formData.firstName.trim(),
        lastName: formData.lastName.trim(),
        phoneNumber: formData.phoneNumber.trim(),
        address: formData.address.trim(),
      });

      const updatedProfile = response.data;
      if (!updatedProfile) {
        throw new Error('The server returned no profile data');
      }
      setProfile(updatedProfile);
      updateUser({
        ...(user || {}),
        firstName: updatedProfile.firstName,
        lastName: updatedProfile.lastName,
        email: updatedProfile.email,
        phoneNumber: updatedProfile.phoneNumber,
        address: updatedProfile.address,
      });
      setFormData({
        firstName: updatedProfile.firstName || '',
        lastName: updatedProfile.lastName || '',
        email: updatedProfile.email || '',
        phoneNumber: updatedProfile.phoneNumber || '',
        address: updatedProfile.address || '',
      });
      showSuccess('Profile updated successfully');
    } catch (err) {
      setError(err.response?.data?.message || err.message || 'Failed to update profile');
    } finally {
      setSaving(false);
    }
  };

  return (
    <div className="account-page">
      <header className="account-page-header">
        <h1>Profile &amp; Security</h1>
        <p>Manage your personal details and account security</p>
      </header>

      {error && <div className="account-page-alert" role="alert">{error}</div>}

      {loading ? (
        <div className="account-profile-loading" role="status" aria-live="polite">
          <span className="account-loading-indicator" aria-hidden="true" />
          <span>Loading your profile...</span>
        </div>
      ) : profile ? (
        <div className="account-profile-grid">
          <section className="account-page-card account-personal-card">
            <h2>Personal Details</h2>
            <form onSubmit={handleSave}>
              <div className="account-profile-fields">
                <div className="account-profile-field">
                  <label htmlFor="firstName">First Name</label>
                  <input
                    id="firstName"
                    name="firstName"
                    type="text"
                    value={formData.firstName}
                    onChange={handleChange}
                    disabled={saving}
                    required
                  />
                </div>
                <div className="account-profile-field">
                  <label htmlFor="lastName">Last Name</label>
                  <input
                    id="lastName"
                    name="lastName"
                    type="text"
                    value={formData.lastName}
                    onChange={handleChange}
                    disabled={saving}
                    required
                  />
                </div>
                <div className="account-profile-field">
                  <label htmlFor="email">Email Address</label>
                  <input
                    id="email"
                    name="email"
                    type="email"
                    value={formData.email}
                    disabled
                    readOnly
                  />
                  <small>Email address cannot be changed.</small>
                </div>
                <div className="account-profile-field">
                  <label htmlFor="phoneNumber">Phone Number</label>
                  <input
                    id="phoneNumber"
                    name="phoneNumber"
                    type="tel"
                    value={formData.phoneNumber}
                    onChange={handleChange}
                    disabled={saving}
                    required
                  />
                </div>
                <div className="account-profile-field account-profile-field-full">
                  <label htmlFor="address">Address</label>
                  <textarea
                    id="address"
                    name="address"
                    rows="3"
                    value={formData.address}
                    onChange={handleChange}
                    disabled={saving}
                    placeholder="Enter your address"
                  />
                </div>
              </div>
              <button type="submit" className="account-page-primary-button" disabled={saving}>
                {saving ? 'Saving...' : 'Save Changes'}
              </button>
            </form>
          </section>

          <aside className="account-page-card account-security-card">
            <h2>Account Security</h2>
            <dl className="account-security-list">
              <div>
                <dt>Status</dt>
                <dd>
                  <span className={`account-status-pill${profile.enabled ? '' : ' account-status-disabled'}`}>
                    <span className="account-status-dot" />
                    {profile.enabled ? 'ACTIVE' : 'DISABLED'}
                  </span>
                </dd>
              </div>
              <div>
                <dt>Member Since</dt>
                <dd>{formatMemberSince(profile.createdAt)}</dd>
              </div>
            </dl>
            <button
              type="button"
              className="account-page-secondary-button"
              onClick={() => showInfo('Password changes are not supported by the current API yet.')}
            >
              Change Password
            </button>
          </aside>
        </div>
      ) : (
        <div className="account-profile-unavailable">
          <p>Profile data is unavailable.</p>
          <button type="button" className="account-page-primary-button" onClick={() => navigate('/login')}>
            Go to Login
          </button>
        </div>
      )}
    </div>
  );
};

export default UserProfile;
import React, { useEffect, useState } from 'react';
import { Link, useLocation, useNavigate } from 'react-router-dom';
import { API_BASE } from '../api/client';
import { useAuth } from '../auth/AuthContext';
import { useToast } from '../hooks/useToast';
import FormField from '../components/FormField';

export function getGoogleOAuthUrl() {
  const backendBase = API_BASE || (typeof window !== 'undefined' && window.location.port === '5173' ? 'http://localhost:8080' : '');
  return `${backendBase}/oauth2/authorization/google`;
}

export default function Login() {
  const { login } = useAuth();
  const { addToast } = useToast();
  const navigate = useNavigate();
  const location = useLocation();
  const redirectTo = location.state?.from || '/';

  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [errors, setErrors] = useState({});
  const [formError, setFormError] = useState('');
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    const params = new URLSearchParams(location.search);
    const oauthError = params.get('oauthError');
    if (oauthError) {
      setFormError(oauthError);
    }
  }, [location.search]);

  const validate = () => {
    const next = {};
    if (!email.trim()) next.email = 'Enter your email address.';
    else if (!/\S+@\S+\.\S+/.test(email)) next.email = 'Enter a valid email address.';
    if (!password) next.password = 'Enter your password.';
    setErrors(next);
    return Object.keys(next).length === 0;
  };

  const handleSubmit = async (e) => {
    e.preventDefault();
    setFormError('');
    if (!validate()) return;

    setBusy(true);
    try {
      const user = await login(email.trim(), password);
      addToast('Logged in.', 'success');
      navigate(user.role === 'ADMIN' ? '/admin' : redirectTo, { replace: true });
    } catch (err) {
      setFormError(err.message || 'Incorrect email or password.');
    } finally {
      setBusy(false);
    }
  };

  const handleGoogleLogin = () => {
    window.location.assign(getGoogleOAuthUrl());
  };

  return (
    <div className="auth-wrapper">
      <div className="glass glass--strong auth-card">
        <div>
          <Link to="/" className="auth-brand">
            <img src="/brand/bidglass-shield-gavel.png" alt="" aria-hidden="true" />
            <span>BidGlass</span>
          </Link>
          <h1 style={{ fontSize: 'var(--text-xl)' }}>Log in</h1>
          <p style={{ color: 'var(--text-dim)', fontSize: 'var(--text-sm)', marginTop: 4 }}>
            Sign in to place bids and track your auctions.
          </p>
        </div>

        {formError && (
          <div className="form-field__error" role="alert">
            {formError}
          </div>
        )}

        <form onSubmit={handleSubmit} noValidate style={{ display: 'flex', flexDirection: 'column', gap: 14 }}>
          <FormField id="login-email" label="Email address" required error={errors.email}>
            <input
              id="login-email"
              type="email"
              required
              aria-required="true"
              className={`form-field__input${errors.email ? ' form-field__input--error' : ''}`}
              placeholder="you@example.com"
              value={email}
              onChange={(e) => setEmail(e.target.value)}
            />
          </FormField>

          <FormField id="login-password" label="Password" required error={errors.password}>
            <input
              id="login-password"
              type="password"
              required
              aria-required="true"
              className={`form-field__input${errors.password ? ' form-field__input--error' : ''}`}
              placeholder="Enter your password"
              value={password}
              onChange={(e) => setPassword(e.target.value)}
            />
          </FormField>

          <button type="submit" className="btn btn--primary" disabled={busy}>
            {busy ? 'Logging in…' : 'Log in'}
          </button>
        </form>

        <div className="auth-divider">or</div>

        <button
          type="button"
          className="btn btn--secondary"
          onClick={handleGoogleLogin}
          disabled={busy}
          style={{ width: '100%', display: 'inline-flex', alignItems: 'center', justifyContent: 'center', gap: 10 }}
        >
          <svg width="18" height="18" viewBox="0 0 48 48" aria-hidden="true">
            <path fill="#FFC107" d="M43.611 20.083H42V20H24v8h11.303C33.654 32.657 29.223 36 24 36c-6.627 0-12-5.373-12-12s5.373-12 12-12c3.059 0 5.842 1.154 7.961 3.039l5.657-5.657C34.046 6.053 29.268 4 24 4 12.955 4 4 12.955 4 24s8.955 20 20 20 20-8.955 20-20c0-1.341-.138-2.65-.389-3.917z" />
            <path fill="#FF3D00" d="m6.306 14.691 6.571 4.819C14.655 15.108 18.961 12 24 12c3.059 0 5.842 1.154 7.961 3.039l5.657-5.657C34.046 6.053 29.268 4 24 4 16.318 4 9.656 8.337 6.306 14.691z" />
            <path fill="#4CAF50" d="M24 44c5.166 0 9.86-1.977 13.409-5.192l-6.19-5.238A11.91 11.91 0 0 1 24 36c-5.202 0-9.619-3.317-11.283-7.946l-6.522 5.025C9.505 39.556 16.227 44 24 44z" />
            <path fill="#1976D2" d="M43.611 20.083H42V20H24v8h11.303a12.04 12.04 0 0 1-4.087 5.571l.003-.002 6.19 5.238C36.971 39.205 44 34 44 24c0-1.341-.138-2.65-.389-3.917z" />
          </svg>
          <span>Continue with Google</span>
        </button>

        <p style={{ fontSize: 'var(--text-sm)', color: 'var(--text-dim)', textAlign: 'center' }}>
          New to BidGlass? <Link to="/register">Create account</Link>
        </p>
      </div>
    </div>
  );
}

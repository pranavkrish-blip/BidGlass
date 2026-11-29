import React, { useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { GoogleLogin } from '@react-oauth/google';
import { useAuth } from '../auth/AuthContext';
import { useToast } from '../hooks/useToast';
import FormField from '../components/FormField';

const hasGoogle = Boolean(import.meta.env.VITE_GOOGLE_CLIENT_ID);

export default function Register() {
  const { register, googleLogin } = useAuth();
  const { addToast } = useToast();
  const navigate = useNavigate();

  const [name, setName] = useState('');
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [errors, setErrors] = useState({});
  const [formError, setFormError] = useState('');
  const [busy, setBusy] = useState(false);

  const validate = () => {
    const next = {};
    if (!name.trim()) next.name = 'Enter your name.';
    if (!email.trim()) next.email = 'Enter your email address.';
    else if (!/\S+@\S+\.\S+/.test(email)) next.email = 'Enter a valid email address.';
    if (!password || password.length < 8) next.password = 'Password must be at least 8 characters.';
    setErrors(next);
    return Object.keys(next).length === 0;
  };

  const handleSubmit = async (e) => {
    e.preventDefault();
    setFormError('');
    if (!validate()) return;

    setBusy(true);
    try {
      await register(name.trim(), email.trim(), password);
      addToast('Account created.', 'success');
      navigate('/', { replace: true });
    } catch (err) {
      setFormError(err.message || 'Could not create account.');
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className="auth-wrapper">
      <div className="glass glass--strong auth-card">
        <div>
          <Link to="/" className="auth-brand">
            <img src="/brand/bidglass-shield-gavel.png" alt="" aria-hidden="true" />
            <span>BidGlass</span>
          </Link>
          <h1 style={{ fontSize: 'var(--text-xl)' }}>Create account</h1>
          <p style={{ color: 'var(--text-dim)', fontSize: 'var(--text-sm)', marginTop: 4 }}>
            Join BidGlass to bid in live and sealed auctions.
          </p>
        </div>

        {formError && (
          <div className="form-field__error" role="alert">
            {formError}
          </div>
        )}

        <form onSubmit={handleSubmit} noValidate style={{ display: 'flex', flexDirection: 'column', gap: 14 }}>
          <FormField id="reg-name" label="Full name" required error={errors.name}>
            <input
              id="reg-name"
              type="text"
              required
              aria-required="true"
              className={`form-field__input${errors.name ? ' form-field__input--error' : ''}`}
              placeholder="e.g. Priya Sharma"
              value={name}
              onChange={(e) => setName(e.target.value)}
            />
          </FormField>

          <FormField id="reg-email" label="Email address" required error={errors.email}>
            <input
              id="reg-email"
              type="email"
              required
              aria-required="true"
              className={`form-field__input${errors.email ? ' form-field__input--error' : ''}`}
              placeholder="you@example.com"
              value={email}
              onChange={(e) => setEmail(e.target.value)}
            />
          </FormField>

          <FormField id="reg-password" label="Password" required error={errors.password} hint="Minimum 8 characters">
            <input
              id="reg-password"
              type="password"
              required
              aria-required="true"
              className={`form-field__input${errors.password ? ' form-field__input--error' : ''}`}
              placeholder="At least 8 characters"
              value={password}
              onChange={(e) => setPassword(e.target.value)}
            />
          </FormField>

          <button type="submit" className="btn btn--primary" disabled={busy}>
            {busy ? 'Creating account…' : 'Register'}
          </button>
        </form>

        {hasGoogle && (
          <>
            <div className="auth-divider">or</div>
            <div style={{ display: 'flex', justifyContent: 'center' }}>
              <GoogleLogin
                onSuccess={async (cred) => {
                  try {
                    await googleLogin(cred.credential);
                    addToast('Logged in.', 'success');
                    navigate('/', { replace: true });
                  } catch (err) {
                    setFormError(err.message || 'Google sign-in failed.');
                  }
                }}
                onError={() => setFormError('Google sign-in could not complete.')}
                text="continue_with"
                theme="filled_black"
                shape="pill"
              />
            </div>
          </>
        )}

        <p style={{ fontSize: 'var(--text-sm)', color: 'var(--text-dim)', textAlign: 'center' }}>
          Already have an account? <Link to="/login">Log in</Link>
        </p>
      </div>
    </div>
  );
}

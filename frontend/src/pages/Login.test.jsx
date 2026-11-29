import React from 'react';
import { describe, it, expect, vi, beforeEach } from 'vitest';
import { render, screen } from '@testing-library/react';
import '@testing-library/jest-dom/vitest';
import { MemoryRouter } from 'react-router-dom';
import Login, { getGoogleOAuthUrl } from './Login';
import { ToastProvider } from '../hooks/useToast';

vi.mock('../auth/AuthContext', () => ({
  useAuth: () => ({
    login: vi.fn(),
  }),
}));

describe('Login page Google OAuth integration', () => {
  beforeEach(() => {
    vi.clearAllMocks();
  });

  it('renders Continue with Google alongside email and password login', () => {
    render(
      <ToastProvider>
        <MemoryRouter initialEntries={['/login']}>
          <Login />
        </MemoryRouter>
      </ToastProvider>
    );

    expect(screen.getByLabelText(/Email address/i)).toBeInTheDocument();
    expect(screen.getByLabelText(/Password/i)).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Log in' })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Continue with Google' })).toBeInTheDocument();
    expect(getGoogleOAuthUrl()).toContain('/oauth2/authorization/google');
  });

  it('displays OAuth error message returned in query string', () => {
    render(
      <ToastProvider>
        <MemoryRouter initialEntries={['/login?oauthError=Google+sign-in+cancelled']}>
          <Login />
        </MemoryRouter>
      </ToastProvider>
    );

    expect(screen.getByRole('alert')).toHaveTextContent('Google sign-in cancelled');
  });
});

import React from 'react';

export default function FormField({
  id,
  label,
  required = false,
  error,
  children,
  hint,
}) {
  return (
    <div className="form-field">
      {label && (
        <label
          htmlFor={id}
          className={`form-field__label${required ? ' form-field__label--required' : ''}`}
        >
          {label}
        </label>
      )}
      {children}
      {hint && !error && (
        <span style={{ fontSize: 'var(--text-xs)', color: 'var(--text-dim)' }}>{hint}</span>
      )}
      {error && (
        <span className="form-field__error" role="alert">
          {error}
        </span>
      )}
    </div>
  );
}

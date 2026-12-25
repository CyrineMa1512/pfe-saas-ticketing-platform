import type { ReactElement, ReactNode } from 'react';

interface AuthButtonProps {
  children: ReactNode;
  onClick?: () => void;
  type?: 'button' | 'submit' | 'reset';
  disabled?: boolean;
}

export function AuthButton({
  children,
  onClick,
  type = 'submit',
  disabled = false,
}: AuthButtonProps): ReactElement {
  return (
    <button type={type} className="auth-button" onClick={onClick} disabled={disabled}>
      {children}
    </button>
  );
}

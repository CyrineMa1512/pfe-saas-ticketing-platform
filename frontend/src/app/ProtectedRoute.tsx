import type { ReactNode, ReactElement } from 'react';
import { Navigate } from 'react-router-dom';
import { useAuth } from '../shared/hooks/useAuth';
import { LoadingScreen } from '../shared/components/LoadingScreen';

interface GuardProps {
  children: ReactNode;
}

export function ProtectedRoute({ children }: GuardProps): ReactElement {
  const { isLoading, isAuthenticated } = useAuth();

  if (isLoading) {
    return <LoadingScreen />;
  }

  if (!isAuthenticated) {
    return <Navigate to="/login" replace />;
  }

  return <>{children}</>;
}

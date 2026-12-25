import {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useState,
  type ReactNode,
} from 'react';
import { get, post } from '../services/api';

export interface AuthMembership {
  tenantId: string;
  tenantName: string;
  membershipRole: string;
  membershipStatus: string;
}

export interface AuthUser {
  id: string;
  email: string;
  displayName: string;
  status: string;
  createdAt: string;
  platformRoles: string[];
  memberships: AuthMembership[];
}

interface AuthContextValue {
  user: AuthUser | null;
  isLoading: boolean;
  isAuthenticated: boolean;
  refreshUser: () => Promise<AuthUser | null>;
  logout: () => Promise<void>;
}

const AuthContext = createContext<AuthContextValue | undefined>(undefined);

export function AuthProvider({ children }: { children: ReactNode }) {
  const [user, setUser] = useState<AuthUser | null>(null);
  const [isLoading, setIsLoading] = useState(true);

  const refreshUser = useCallback(async (): Promise<AuthUser | null> => {
    try {
      const currentUser = await get<AuthUser>('/auth/me');
      setUser(currentUser);
      return currentUser;
    } catch {
      setUser(null);
      return null;
    }
  }, []);

  useEffect(() => {
    const load = async () => {
      await refreshUser();
      setIsLoading(false);
    };
    void load();
  }, [refreshUser]);

  const logout = useCallback(async (): Promise<void> => {
    try {
      await post('/auth/logout');
    } catch {
      // ignore; clear local state regardless
    }
    setUser(null);
  }, []);

  const value: AuthContextValue = {
    user,
    isLoading,
    isAuthenticated: user !== null,
    refreshUser,
    logout,
  };

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth(): AuthContextValue {
  const context = useContext(AuthContext);
  if (!context) {
    throw new Error('useAuth must be used within an AuthProvider');
  }
  return context;
}

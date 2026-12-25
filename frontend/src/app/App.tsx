import { Router } from './router';
import { ThemeProvider } from '../shared/hooks/useTheme';
import { AuthProvider } from '../shared/hooks/useAuth';

export function App() {
  return (
    <ThemeProvider>
      <AuthProvider>
        <Router />
      </AuthProvider>
    </ThemeProvider>
  );
}

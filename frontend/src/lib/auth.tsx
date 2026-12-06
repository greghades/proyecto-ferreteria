import {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useMemo,
  useState,
  type ReactNode,
} from "react";
import {
  clearStoredToken,
  createManualExchangeRate,
  fetchCurrentExchangeRate,
  fetchMe,
  getStoredToken,
  loginRequest,
  setStoredToken,
  setUnauthorizedHandler,
  syncBcvExchangeRate,
  type AuthUser,
  type BcvSyncResult,
  type ExchangeRateDto,
} from "@/services/api";

export type AuthContextValue = {
  user: AuthUser | null;
  isAuthenticated: boolean;
  isLoading: boolean;
  exchangeRate: ExchangeRateDto | null;
  login: (username: string, password: string) => Promise<AuthUser>;
  logout: () => void;
  refreshExchangeRate: () => Promise<ExchangeRateDto | null>;
  saveManualRate: (rateVesPerUsd: number, reason?: string) => Promise<ExchangeRateDto>;
  syncBcvRate: () => Promise<BcvSyncResult>;
};

const AuthContext = createContext<AuthContextValue | null>(null);

export function AuthProvider({ children }: { children: ReactNode }) {
  const [user, setUser] = useState<AuthUser | null>(null);
  const [exchangeRate, setExchangeRate] = useState<ExchangeRateDto | null>(null);
  const [isLoading, setIsLoading] = useState<boolean>(true);

  const logout = useCallback(() => {
    clearStoredToken();
    setUser(null);
    setExchangeRate(null);
  }, []);

  useEffect(() => {
    setUnauthorizedHandler(() => {
      setUser(null);
      setExchangeRate(null);
    });
    return () => setUnauthorizedHandler(null);
  }, []);

  const refreshExchangeRate = useCallback(async () => {
    try {
      const current = await fetchCurrentExchangeRate();
      setExchangeRate(current);
      return current;
    } catch {
      return null;
    }
  }, []);

  useEffect(() => {
    let active = true;
    const bootstrap = async () => {
      const token = getStoredToken();
      if (!token) {
        if (active) setIsLoading(false);
        return;
      }

      try {
        const me = await fetchMe();
        if (!active) return;
        setUser(me);
        try {
          const current = await fetchCurrentExchangeRate();
          if (active) setExchangeRate(current);
        } catch {
          // Mantener sesión activa aun si falla consulta puntual de tasa
        }
      } catch {
        clearStoredToken();
        if (active) {
          setUser(null);
          setExchangeRate(null);
        }
      } finally {
        if (active) setIsLoading(false);
      }
    };

    void bootstrap();
    return () => {
      active = false;
    };
  }, []);

  const login = useCallback(async (username: string, password: string) => {
    const result = await loginRequest({ username: username.trim(), password });
    setStoredToken(result.accessToken);
    setUser(result.user);
    try {
      const current = await fetchCurrentExchangeRate();
      setExchangeRate(current);
    } catch {
      // Ignorar si no hay tasa disponible todavía
    }
    return result.user;
  }, []);

  const saveManualRate = useCallback(async (rateVesPerUsd: number, reason?: string) => {
    const saved = await createManualExchangeRate(rateVesPerUsd, reason);
    setExchangeRate(saved);
    return saved;
  }, []);

  const syncBcvRate = useCallback(async () => {
    const res = await syncBcvExchangeRate();
    if (res.currentRate) {
      setExchangeRate(res.currentRate);
    }
    return res;
  }, []);

  const value = useMemo<AuthContextValue>(
    () => ({
      user,
      isAuthenticated: user !== null,
      isLoading,
      exchangeRate,
      login,
      logout,
      refreshExchangeRate,
      saveManualRate,
      syncBcvRate,
    }),
    [user, isLoading, exchangeRate, login, logout, refreshExchangeRate, saveManualRate, syncBcvRate],
  );

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useOptionalAuth(): AuthContextValue | null {
  return useContext(AuthContext);
}

export function useAuth(): AuthContextValue {
  const ctx = useContext(AuthContext);
  if (!ctx) throw new Error("useAuth debe usarse dentro de AuthProvider");
  return ctx;
}

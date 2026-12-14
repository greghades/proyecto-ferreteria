import { QueryClientContext } from "@tanstack/react-query";
import {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useMemo,
  useRef,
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
  syncBcvAutoExchangeRate,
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
  syncBcvAuto: () => Promise<BcvSyncResult | null>;
};

const AuthContext = createContext<AuthContextValue | null>(null);

export function AuthProvider({ children }: { children: ReactNode }) {
  const queryClient = useContext(QueryClientContext);
  const [user, setUser] = useState<AuthUser | null>(null);
  const [exchangeRate, setExchangeRate] = useState<ExchangeRateDto | null>(null);
  const [isLoading, setIsLoading] = useState<boolean>(true);
  const exchangeRateRef = useRef<ExchangeRateDto | null>(null);

  const applyExchangeRate = useCallback(
    (next: ExchangeRateDto | null) => {
      const prev = exchangeRateRef.current;
      exchangeRateRef.current = next;
      setExchangeRate(next);

      if (
        next &&
        queryClient &&
        (!prev || prev.id !== next.id || prev.rateVesPerUsd !== next.rateVesPerUsd)
      ) {
        void queryClient.invalidateQueries({ queryKey: ["catalog-products"] });
        void queryClient.invalidateQueries({ queryKey: ["pos-products"] });
        void queryClient.invalidateQueries({ queryKey: ["exchange-rate-history"] });
      }
    },
    [queryClient],
  );

  const logout = useCallback(() => {
    clearStoredToken();
    setUser(null);
    applyExchangeRate(null);
  }, [applyExchangeRate]);

  useEffect(() => {
    setUnauthorizedHandler(() => {
      setUser(null);
      applyExchangeRate(null);
    });
    return () => setUnauthorizedHandler(null);
  }, [applyExchangeRate]);

  const refreshExchangeRate = useCallback(async () => {
    try {
      const current = await fetchCurrentExchangeRate();
      applyExchangeRate(current);
      return current;
    } catch {
      return null;
    }
  }, [applyExchangeRate]);

  const syncBcvAuto = useCallback(async (): Promise<BcvSyncResult | null> => {
    try {
      const res = await syncBcvAutoExchangeRate();
      if (res.currentRate) {
        applyExchangeRate(res.currentRate);
      }
      return res;
    } catch {
      // Modo offline-first: nunca bloquear navegación si falla la consulta automática
      return null;
    }
  }, [applyExchangeRate]);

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
          if (active) applyExchangeRate(current);
        } catch {
          // Mantener sesión activa aun si falla consulta puntual de tasa
        }
        // Sincronización automática no bloqueante al abrir la aplicación
        void syncBcvAutoExchangeRate()
          .then((res) => {
            if (active && res.currentRate) {
              applyExchangeRate(res.currentRate);
            }
          })
          .catch(() => {
            // Fallo silencioso offline
          });
      } catch {
        clearStoredToken();
        if (active) {
          setUser(null);
          applyExchangeRate(null);
        }
      } finally {
        if (active) setIsLoading(false);
      }
    };

    void bootstrap();
    return () => {
      active = false;
    };
  }, [applyExchangeRate]);

  const login = useCallback(
    async (username: string, password: string) => {
      const result = await loginRequest({ username: username.trim(), password });
      setStoredToken(result.accessToken);
      setUser(result.user);
      try {
        const current = await fetchCurrentExchangeRate();
        applyExchangeRate(current);
      } catch {
        // Ignorar si no hay tasa disponible todavía
      }
      void syncBcvAuto();
      return result.user;
    },
    [applyExchangeRate, syncBcvAuto],
  );

  const saveManualRate = useCallback(
    async (rateVesPerUsd: number, reason?: string) => {
      const saved = await createManualExchangeRate(rateVesPerUsd, reason);
      applyExchangeRate(saved);
      return saved;
    },
    [applyExchangeRate],
  );

  const syncBcvRate = useCallback(async () => {
    const res = await syncBcvExchangeRate();
    if (res.currentRate) {
      applyExchangeRate(res.currentRate);
    }
    return res;
  }, [applyExchangeRate]);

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
      syncBcvAuto,
    }),
    [
      user,
      isLoading,
      exchangeRate,
      login,
      logout,
      refreshExchangeRate,
      saveManualRate,
      syncBcvRate,
      syncBcvAuto,
    ],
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

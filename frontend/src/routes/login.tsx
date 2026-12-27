import { createFileRoute, useNavigate } from "@tanstack/react-router";
import { useEffect, useState, type FormEvent } from "react";
import { AlertCircle, Loader2, Lock, ShieldCheck, Sparkles, User, UserCheck } from "lucide-react";
import { BrandLogo } from "@/components/app/BrandLogo";
import { meta } from "@/components/app/AppShell";
import { useAuth } from "@/lib/auth";
import { ApiError, fetchDemoConfig, type DemoAccountDto, type DemoConfigDto } from "@/services/api";
import { Button } from "@/components/ui/button";
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from "@/components/ui/card";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";

export const Route = createFileRoute("/login")({
  head: () => meta("Iniciar sesión", "Acceso al sistema de gestión y punto de venta de Ferretería V&M."),
  component: LoginPage,
});

function LoginPage() {
  const { login } = useAuth();
  const navigate = useNavigate();
  const [username, setUsername] = useState("");
  const [password, setPassword] = useState("");
  const [errorMsg, setErrorMsg] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);
  const [demoConfig, setDemoConfig] = useState<DemoConfigDto | null>(null);

  useEffect(() => {
    let active = true;
    fetchDemoConfig()
      .then((cfg) => {
        if (active && cfg.demoMode && cfg.accounts.length > 0) {
          setDemoConfig(cfg);
        }
      })
      .catch(() => {
        // Silencioso: si no está disponible o falla la consulta, el bloque demo permanece oculto.
      });
    return () => {
      active = false;
    };
  }, []);

  const performLogin = async (userVal: string, passVal: string) => {
    setErrorMsg(null);
    setSubmitting(true);
    try {
      const user = await login(userVal, passVal);
      await navigate({ to: user.role === "ADMIN" ? "/" : "/catalogo", replace: true });
    } catch (err) {
      if (err instanceof ApiError) {
        setErrorMsg(err.message);
      } else {
        setErrorMsg("No se pudo iniciar sesión. Verifica tu conexión con el servidor local.");
      }
    } finally {
      setSubmitting(false);
    }
  };

  const handleSubmit = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    setErrorMsg(null);

    if (!username.trim() || !password) {
      setErrorMsg("Ingresa tu usuario y contraseña.");
      return;
    }

    await performLogin(username, password);
  };

  const handleDemoLogin = async (account: DemoAccountDto) => {
    setUsername(account.username);
    setPassword(account.password);
    await performLogin(account.username, account.password);
  };

  return (
    <div className="flex min-h-screen items-center justify-center bg-background px-4 py-10">
      <div className="w-full max-w-md space-y-6">
        <div className="flex flex-col items-center text-center">
          <BrandLogo className="size-16 border border-border shadow-sm" />
          <h1 className="mt-4 text-2xl font-bold tracking-tight text-foreground">
            Ferretería V&amp;M
          </h1>
          <p className="text-sm font-medium text-primary">Construimos tus sueños</p>
        </div>

        <Card className="border-border shadow-sm">
          <CardHeader className="space-y-1">
            <CardTitle className="text-xl">Iniciar sesión</CardTitle>
            <CardDescription>
              Ingresa con tu usuario asignado para acceder al mostrador o administración.
            </CardDescription>
          </CardHeader>
          <CardContent>
            <form onSubmit={handleSubmit} className="space-y-4">
              {errorMsg && (
                <div
                  role="alert"
                  className="flex items-start gap-2 rounded-md border border-destructive/40 bg-destructive/10 px-3 py-2.5 text-sm text-destructive"
                >
                  <AlertCircle className="mt-0.5 size-4 shrink-0" />
                  <span>{errorMsg}</span>
                </div>
              )}

              <div className="space-y-1.5">
                <Label htmlFor="login-username">Usuario</Label>
                <div className="relative">
                  <User className="pointer-events-none absolute left-3 top-1/2 size-4 -translate-y-1/2 text-muted-foreground" />
                  <Input
                    id="login-username"
                    name="username"
                    autoComplete="username"
                    autoFocus
                    placeholder="Ej. admin o operador"
                    className="pl-9"
                    value={username}
                    onChange={(e) => setUsername(e.target.value)}
                    disabled={submitting}
                  />
                </div>
              </div>

              <div className="space-y-1.5">
                <Label htmlFor="login-password">Contraseña</Label>
                <div className="relative">
                  <Lock className="pointer-events-none absolute left-3 top-1/2 size-4 -translate-y-1/2 text-muted-foreground" />
                  <Input
                    id="login-password"
                    name="password"
                    type="password"
                    autoComplete="current-password"
                    placeholder="••••••••"
                    className="pl-9"
                    value={password}
                    onChange={(e) => setPassword(e.target.value)}
                    disabled={submitting}
                  />
                </div>
              </div>

              <Button type="submit" className="w-full" disabled={submitting}>
                {submitting ? (
                  <>
                    <Loader2 className="mr-2 size-4 animate-spin" />
                    Ingresando…
                  </>
                ) : (
                  "Iniciar sesión"
                )}
              </Button>
            </form>
          </CardContent>
        </Card>

        {demoConfig?.demoMode && demoConfig.accounts.length > 0 && (
          <Card className="border-primary/25 bg-primary/5 shadow-sm">
            <CardHeader className="pb-3">
              <div className="flex items-center gap-2 text-sm font-semibold text-primary">
                <Sparkles className="size-4" />
                <span>Modo Demo</span>
              </div>
              <CardDescription className="text-xs">
                Entorno de demostración con datos precargados. Ingresa en un clic con un rol de prueba.
              </CardDescription>
            </CardHeader>
            <CardContent className="space-y-2.5">
              <div className="grid grid-cols-1 gap-2 sm:grid-cols-2">
                {demoConfig.accounts.map((account) => {
                  const isAdmin = account.role === "ADMIN";
                  return (
                    <Button
                      key={account.username}
                      type="button"
                      variant={isAdmin ? "default" : "outline"}
                      className="w-full justify-start"
                      disabled={submitting}
                      onClick={() => void handleDemoLogin(account)}
                    >
                      {isAdmin ? (
                        <ShieldCheck className="mr-2 size-4 shrink-0" />
                      ) : (
                        <UserCheck className="mr-2 size-4 shrink-0" />
                      )}
                      <span>{isAdmin ? "Entrar como Admin" : "Entrar como Operador"}</span>
                    </Button>
                  );
                })}
              </div>
              <div className="flex flex-wrap gap-x-4 gap-y-1 pt-1 text-[11px] text-muted-foreground">
                {demoConfig.accounts.map((account) => (
                  <span key={`${account.username}-creds`} className="font-mono">
                    {account.username} / {account.password}
                  </span>
                ))}
              </div>
            </CardContent>
          </Card>
        )}
      </div>
    </div>
  );
}

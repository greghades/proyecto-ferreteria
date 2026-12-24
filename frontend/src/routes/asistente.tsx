import { createFileRoute } from "@tanstack/react-router";
import { useState } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import {
  Bell,
  Bot,
  CheckCheck,
  CheckCircle2,
  MessageSquare,
  Send,
  ShieldAlert,
  UserCheck,
  XCircle,
} from "lucide-react";
import { toast } from "sonner";
import { AdminOnly, PageHeader, meta } from "@/components/app/AppShell";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { Card, CardContent, CardHeader, CardTitle } from "@/components/ui/card";
import { Input } from "@/components/ui/input";
import { Tabs, TabsContent, TabsList, TabsTrigger } from "@/components/ui/tabs";
import {
  ApiError,
  closeWhatsappConversation,
  fetchAdminNotifications,
  fetchWhatsappConversations,
  fetchWhatsappMessages,
  markAllAdminNotificationsRead,
  markAdminNotificationRead,
  releaseWhatsappConversation,
  sendAdminChatMessage,
  sendWhatsappHumanReply,
  takeOverWhatsappConversation,
  type ConversationStatus,
} from "@/services/api";

export const Route = createFileRoute("/asistente")({
  head: () => meta("Asistente IA y Monitor WhatsApp"),
  component: AsistentePage,
});

type LocalChatTurn = {
  id: string;
  role: "ADMIN" | "ASSISTANT";
  text: string;
};

const STATUS_LABELS: Record<ConversationStatus, string> = {
  BOT_ACTIVE: "Bot activo",
  NEEDS_HUMAN: "Requiere humano",
  HUMAN_HANDLING: "Control humano",
  CLOSED: "Cerrada",
};

const STATUS_VARIANT: Record<ConversationStatus, "default" | "secondary" | "destructive" | "outline"> = {
  BOT_ACTIVE: "secondary",
  NEEDS_HUMAN: "destructive",
  HUMAN_HANDLING: "default",
  CLOSED: "outline",
};

function AsistentePage() {
  const qc = useQueryClient();

  // --- Tab 1: Chat Asistente Admin ---
  const [chatInput, setChatInput] = useState("");
  const [sessionId] = useState(() => `admin-${Date.now()}`);
  const [chatHistory, setChatHistory] = useState<LocalChatTurn[]>([
    {
      id: "welcome",
      role: "ASSISTANT",
      text: "Hola, soy el asistente ejecutivo de Ferretería V&M. Puedes consultarme ventas del día, productos con stock bajo, tasa BCV, cuentas por cobrar/pagar o políticas del negocio.",
    },
  ]);

  const chatMutation = useMutation({
    mutationFn: (message: string) => sendAdminChatMessage(message, sessionId),
    onSuccess: (res) => {
      setChatHistory((prev) => [
        ...prev,
        { id: `assistant-${Date.now()}`, role: "ASSISTANT", text: res.reply },
      ]);
    },
    onError: (err) => {
      const msg = err instanceof ApiError ? err.message : "No se pudo consultar al asistente IA";
      toast.error(msg);
    },
  });

  const handleSendChat = (e: React.FormEvent) => {
    e.preventDefault();
    const trimmed = chatInput.trim();
    if (!trimmed || chatMutation.isPending) return;
    setChatHistory((prev) => [
      ...prev,
      { id: `admin-${Date.now()}`, role: "ADMIN", text: trimmed },
    ]);
    setChatInput("");
    chatMutation.mutate(trimmed);
  };

  // --- Tab 2: Monitor WhatsApp ---
  const [statusFilter, setStatusFilter] = useState<ConversationStatus | "ALL">("ALL");
  const [selectedConvId, setSelectedConvId] = useState<number | null>(null);
  const [replyText, setReplyText] = useState("");

  const conversationsQuery = useQuery({
    queryKey: ["admin-ai-conversations", statusFilter],
    queryFn: () =>
      fetchWhatsappConversations(statusFilter === "ALL" ? undefined : statusFilter),
    refetchInterval: 5000,
  });

  const conversations = conversationsQuery.data ?? [];
  const selectedConv =
    conversations.find((c) => c.id === selectedConvId) ?? conversations[0] ?? null;

  const messagesQuery = useQuery({
    queryKey: ["admin-ai-messages", selectedConv?.id ?? null],
    queryFn: () => fetchWhatsappMessages(selectedConv!.id),
    enabled: Boolean(selectedConv),
    refetchInterval: 5000,
  });

  const replyMutation = useMutation({
    mutationFn: ({ id, message }: { id: number; message: string }) =>
      sendWhatsappHumanReply(id, message),
    onSuccess: () => {
      setReplyText("");
      qc.invalidateQueries({ queryKey: ["admin-ai-conversations"] });
      qc.invalidateQueries({ queryKey: ["admin-ai-messages", selectedConv?.id ?? null] });
      toast.success("Mensaje enviado por WhatsApp");
    },
    onError: (err) => {
      toast.error(err instanceof ApiError ? err.message : "Error enviando mensaje");
    },
  });

  const transitionMutation = useMutation({
    mutationFn: ({ id, action }: { id: number; action: "takeover" | "release" | "close" }) => {
      if (action === "takeover") return takeOverWhatsappConversation(id);
      if (action === "release") return releaseWhatsappConversation(id);
      return closeWhatsappConversation(id);
    },
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ["admin-ai-conversations"] });
      toast.success("Estado de conversación actualizado");
    },
    onError: (err) => {
      toast.error(err instanceof ApiError ? err.message : "Error actualizando estado");
    },
  });

  // --- Tab 3: Notificaciones ---
  const notificationsQuery = useQuery({
    queryKey: ["admin-ai-notifications"],
    queryFn: () => fetchAdminNotifications(false),
    refetchInterval: 15000,
  });

  const markReadMutation = useMutation({
    mutationFn: markAdminNotificationRead,
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ["admin-ai-notifications"] });
      qc.invalidateQueries({ queryKey: ["admin-ai-notifications-badge"] });
    },
  });

  const markAllReadMutation = useMutation({
    mutationFn: markAllAdminNotificationsRead,
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ["admin-ai-notifications"] });
      qc.invalidateQueries({ queryKey: ["admin-ai-notifications-badge"] });
      toast.success("Todas las notificaciones marcadas como leídas");
    },
  });

  const unreadCount = notificationsQuery.data?.unreadCount ?? 0;
  const notifications = notificationsQuery.data?.items ?? [];

  return (
    <AdminOnly>
      <div className="space-y-6">
        <PageHeader
          title="Asistente IA y Monitor WhatsApp"
          subtitle="Consulta operativa para administración, supervisión de WhatsApp con control humano y alertas proactivas."
        />

        <Tabs defaultValue="chat" className="space-y-4">
          <TabsList>
            <TabsTrigger value="chat" className="gap-2">
              <Bot className="size-4" />
              Chat Asistente
            </TabsTrigger>
            <TabsTrigger value="whatsapp" className="gap-2">
              <MessageSquare className="size-4" />
              Monitor WhatsApp
            </TabsTrigger>
            <TabsTrigger value="notifications" className="gap-2">
              <Bell className="size-4" />
              Notificaciones
              {unreadCount > 0 && (
                <Badge variant="destructive" className="ml-1 px-1.5 py-0 text-[11px]">
                  {unreadCount}
                </Badge>
              )}
            </TabsTrigger>
          </TabsList>

          {/* TAB 1: CHAT ASISTENTE ADMIN */}
          <TabsContent value="chat">
            <Card>
              <CardHeader>
                <CardTitle className="flex items-center gap-2 text-base">
                  <Bot className="size-4 text-primary" />
                  Asistente Ejecutivo (Gemini + RAG + ERP)
                </CardTitle>
              </CardHeader>
              <CardContent className="space-y-4">
                <div className="flex max-h-[420px] flex-col gap-3 overflow-y-auto rounded-md border bg-muted/30 p-4">
                  {chatHistory.map((turn) => (
                    <div
                      key={turn.id}
                      className={`max-w-[85%] rounded-lg px-3.5 py-2.5 text-sm whitespace-pre-wrap ${
                        turn.role === "ADMIN"
                          ? "self-end bg-primary text-primary-foreground"
                          : "self-start border bg-card text-foreground"
                      }`}
                    >
                      {turn.text}
                    </div>
                  ))}
                  {chatMutation.isPending && (
                    <div className="self-start rounded-lg border bg-card px-3.5 py-2 text-sm text-muted-foreground">
                      Consultando al asistente...
                    </div>
                  )}
                </div>

                <form onSubmit={handleSendChat} className="flex gap-2">
                  <Input
                    value={chatInput}
                    onChange={(e) => setChatInput(e.target.value)}
                    placeholder="Ej: ¿Cuánto vendimos hoy y qué productos tienen stock bajo?"
                    disabled={chatMutation.isPending}
                  />
                  <Button type="submit" disabled={chatMutation.isPending || !chatInput.trim()}>
                    <Send className="mr-1.5 size-4" />
                    Enviar
                  </Button>
                </form>
              </CardContent>
            </Card>
          </TabsContent>

          {/* TAB 2: MONITOR WHATSAPP */}
          <TabsContent value="whatsapp">
            <div className="grid gap-4 lg:grid-cols-12">
              <Card className="lg:col-span-5">
                <CardHeader className="space-y-3">
                  <CardTitle className="text-base">Conversaciones</CardTitle>
                  <div className="flex flex-wrap gap-1.5">
                    {(["ALL", "NEEDS_HUMAN", "HUMAN_HANDLING", "BOT_ACTIVE", "CLOSED"] as const).map(
                      (st) => (
                        <Button
                          key={st}
                          size="sm"
                          variant={statusFilter === st ? "default" : "outline"}
                          onClick={() => setStatusFilter(st)}
                        >
                          {st === "ALL" ? "Todas" : STATUS_LABELS[st]}
                        </Button>
                      ),
                    )}
                  </div>
                </CardHeader>
                <CardContent className="space-y-2">
                  {conversations.length === 0 ? (
                    <p className="text-sm text-muted-foreground">
                      No hay conversaciones registradas para este filtro.
                    </p>
                  ) : (
                    conversations.map((conv) => (
                      <button
                        key={conv.id}
                        type="button"
                        onClick={() => setSelectedConvId(conv.id)}
                        className={`w-full rounded-md border p-3 text-left transition-colors ${
                          selectedConv?.id === conv.id
                            ? "border-primary bg-primary/5"
                            : "hover:bg-muted/50"
                        }`}
                      >
                        <div className="flex items-center justify-between gap-2">
                          <span className="truncate font-medium text-sm">
                            {conv.contactName || conv.remoteJid}
                          </span>
                          <Badge variant={STATUS_VARIANT[conv.status]}>
                            {STATUS_LABELS[conv.status]}
                          </Badge>
                        </div>
                        <p className="mt-1 truncate text-xs text-muted-foreground">
                          {conv.lastMessagePreview || "Sin mensajes"}
                        </p>
                      </button>
                    ))
                  )}
                </CardContent>
              </Card>

              <Card className="lg:col-span-7">
                <CardHeader className="flex flex-row flex-wrap items-center justify-between gap-2">
                  <div>
                    <CardTitle className="text-base">
                      {selectedConv
                        ? selectedConv.contactName || selectedConv.remoteJid
                        : "Selecciona una conversación"}
                    </CardTitle>
                    {selectedConv && (
                      <p className="text-xs text-muted-foreground">{selectedConv.remoteJid}</p>
                    )}
                  </div>
                  {selectedConv && (
                    <div className="flex flex-wrap gap-2">
                      {selectedConv.status !== "HUMAN_HANDLING" && (
                        <Button
                          size="sm"
                          variant="default"
                          onClick={() =>
                            transitionMutation.mutate({ id: selectedConv.id, action: "takeover" })
                          }
                          disabled={transitionMutation.isPending}
                        >
                          <UserCheck className="mr-1.5 size-3.5" />
                          Tomar control
                        </Button>
                      )}
                      {selectedConv.status !== "BOT_ACTIVE" && (
                        <Button
                          size="sm"
                          variant="outline"
                          onClick={() =>
                            transitionMutation.mutate({ id: selectedConv.id, action: "release" })
                          }
                          disabled={transitionMutation.isPending}
                        >
                          <Bot className="mr-1.5 size-3.5" />
                          Devolver al bot
                        </Button>
                      )}
                      {selectedConv.status !== "CLOSED" && (
                        <Button
                          size="sm"
                          variant="ghost"
                          onClick={() =>
                            transitionMutation.mutate({ id: selectedConv.id, action: "close" })
                          }
                          disabled={transitionMutation.isPending}
                        >
                          <XCircle className="mr-1.5 size-3.5" />
                          Cerrar
                        </Button>
                      )}
                    </div>
                  )}
                </CardHeader>
                <CardContent className="space-y-4">
                  <div className="flex max-h-[360px] flex-col gap-2.5 overflow-y-auto rounded-md border bg-muted/30 p-3">
                    {!selectedConv ? (
                      <p className="text-sm text-muted-foreground">
                        Elige una conversación de la izquierda para ver su historial.
                      </p>
                    ) : (messagesQuery.data ?? []).length === 0 ? (
                      <p className="text-sm text-muted-foreground">Sin mensajes aún.</p>
                    ) : (
                      (messagesQuery.data ?? []).map((msg) => (
                        <div
                          key={msg.id}
                          className={`max-w-[85%] rounded-lg px-3 py-2 text-sm whitespace-pre-wrap ${
                            msg.senderRole === "USER"
                              ? "self-start border bg-card"
                              : msg.senderRole === "ADMIN"
                                ? "self-end bg-primary text-primary-foreground"
                                : "self-end bg-secondary text-secondary-foreground"
                          }`}
                        >
                          <div className="mb-0.5 text-[10px] font-semibold uppercase opacity-75">
                            {msg.senderRole}
                          </div>
                          {msg.body}
                        </div>
                      ))
                    )}
                  </div>

                  {selectedConv && (
                    <form
                      onSubmit={(e) => {
                        e.preventDefault();
                        const trimmed = replyText.trim();
                        if (!trimmed || replyMutation.isPending) return;
                        replyMutation.mutate({ id: selectedConv.id, message: trimmed });
                      }}
                      className="flex gap-2"
                    >
                      <Input
                        value={replyText}
                        onChange={(e) => setReplyText(e.target.value)}
                        placeholder="Responder directamente al cliente por WhatsApp..."
                        disabled={replyMutation.isPending}
                      />
                      <Button
                        type="submit"
                        disabled={replyMutation.isPending || !replyText.trim()}
                      >
                        <Send className="mr-1.5 size-4" />
                        Enviar
                      </Button>
                    </form>
                  )}
                </CardContent>
              </Card>
            </div>
          </TabsContent>

          {/* TAB 3: NOTIFICACIONES */}
          <TabsContent value="notifications">
            <Card>
              <CardHeader className="flex flex-row items-center justify-between">
                <CardTitle className="flex items-center gap-2 text-base">
                  <ShieldAlert className="size-4 text-primary" />
                  Alertas Proactivas ({unreadCount} sin leer)
                </CardTitle>
                <Button
                  size="sm"
                  variant="outline"
                  onClick={() => markAllReadMutation.mutate()}
                  disabled={unreadCount === 0 || markAllReadMutation.isPending}
                >
                  <CheckCheck className="mr-1.5 size-4" />
                  Marcar todas leídas
                </Button>
              </CardHeader>
              <CardContent className="space-y-3">
                {notifications.length === 0 ? (
                  <p className="text-sm text-muted-foreground">No hay notificaciones registradas.</p>
                ) : (
                  notifications.map((n) => (
                    <div
                      key={n.id}
                      className={`flex items-start justify-between gap-3 rounded-md border p-3 ${
                        n.read ? "bg-card opacity-75" : "border-primary/40 bg-primary/5"
                      }`}
                    >
                      <div className="space-y-1">
                        <div className="flex items-center gap-2">
                          <Badge
                            variant={
                              n.severity === "CRITICAL"
                                ? "destructive"
                                : n.severity === "WARNING"
                                  ? "default"
                                  : "secondary"
                            }
                          >
                            {n.type}
                          </Badge>
                          <span className="font-medium text-sm">{n.title}</span>
                        </div>
                        <p className="text-sm text-muted-foreground">{n.message}</p>
                      </div>
                      {!n.read && (
                        <Button
                          size="sm"
                          variant="ghost"
                          onClick={() => markReadMutation.mutate(n.id)}
                          disabled={markReadMutation.isPending}
                        >
                          <CheckCircle2 className="mr-1 size-4" />
                          Leída
                        </Button>
                      )}
                    </div>
                  ))
                )}
              </CardContent>
            </Card>
          </TabsContent>
        </Tabs>
      </div>
    </AdminOnly>
  );
}

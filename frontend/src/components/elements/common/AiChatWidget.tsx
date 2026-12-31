import { useEffect, useRef, useState } from "react";
import { useLocation } from "react-router-dom";
import {
  MessageSquare,
  Plus,
  Send,
  Sparkles,
  X,
} from "lucide-react";
import { useMutation } from "@tanstack/react-query";
import AiAnswer from "@/components/elements/common/AiAnswer";
import {
  getAiMessage,
  type AiAnswer as AiAnswerType,
  type AiType,
} from "@/api/ai";

type ChatMessage = {
  id: string;
  role: "user" | "assistant";
  text: string;
  answer?: AiAnswerType;
};

type Conversation = {
  id: string;
  title: string;
  messages: ChatMessage[];
};

const initialConversation: Conversation = {
  id: "c-1",
  title: "New chat",
  messages: [],
};

const AiChatWidget = () => {
  const { pathname } = useLocation();
  const [isOpen, setIsOpen] = useState(false);
  const [conversations, setConversations] = useState<Conversation[]>([
    initialConversation,
  ]);
  const [activeId, setActiveId] = useState<string>("c-1");
  const [input, setInput] = useState("");
  const messagesEndRef = useRef<HTMLDivElement>(null);

  const showButton =
    pathname.startsWith("/customer") ||
    pathname.endsWith("/customer") ||
    pathname.startsWith("/owner") ||
    pathname.endsWith("/owner");

  const activeConversation =
    conversations.find((c) => c.id === activeId) ?? conversations[0];

  const { mutate: getMessage, isPending } = useMutation({
    mutationKey: ["get-ai-message"],
    mutationFn: (msg: string) => getAiMessage(msg),
    onSuccess: (answer) => {
      const reply: ChatMessage = {
        id: `a-${Date.now()}`,
        role: "assistant",
        text: answer.note || "No suggestion.",
        answer,
      };
      setConversations((prev) =>
        prev.map((c) =>
          c.id === activeId
            ? { ...c, messages: [...c.messages, reply] }
            : c,
        ),
      );
    },
    onError: (err) => {
      console.log(err);
      const reply: ChatMessage = {
        id: `a-${Date.now()}`,
        role: "assistant",
        text: "Something went wrong. Please try again.",
      };
      setConversations((prev) =>
        prev.map((c) =>
          c.id === activeId
            ? { ...c, messages: [...c.messages, reply] }
            : c,
        ),
      );
    },
  });

  useEffect(() => {
    if (!isOpen) return;
    const onKey = (e: KeyboardEvent) => {
      if (e.key === "Escape") setIsOpen(false);
    };
    document.addEventListener("keydown", onKey);
    document.body.style.overflow = "hidden";
    return () => {
      document.removeEventListener("keydown", onKey);
      document.body.style.overflow = "unset";
    };
  }, [isOpen]);

  useEffect(() => {
    messagesEndRef.current?.scrollIntoView({ behavior: "smooth" });
  }, [activeId, isOpen, activeConversation?.messages.length]);

  if (!showButton) return null;

  const handleSee = (_type: AiType, _item: unknown) => {
    // TODO: future redirect, for example:
    // navigate(`/customer/book-now?serviceId=${item.serviceId}&date=${item.date}&time=${item.time}`);
  };

  const handleSend = () => {
    const text = input.trim();
    if (!text) return;
    const userMessage: ChatMessage = {
      id: `u-${Date.now()}`,
      role: "user",
      text,
    };
    setConversations((prev) =>
      prev.map((c) =>
        c.id === activeId
          ? {
              ...c,
              title: c.messages.length === 0 ? text.slice(0, 40) : c.title,
              messages: [...c.messages, userMessage],
            }
          : c,
      ),
    );
    setInput("");
    getMessage(text);
  };

  const handleNewChat = () => {
    const id = `c-${Date.now()}`;
    const fresh: Conversation = { id, title: "New chat", messages: [] };
    setConversations((prev) => [fresh, ...prev]);
    setActiveId(id);
  };

  return (
    <>
      <button
        type="button"
        onClick={() => setIsOpen(true)}
        className="fixed bottom-6 right-6 z-40 flex items-center gap-2 rounded-full bg-[#0891B2] px-5 py-3 text-sm font-semibold text-white shadow-lg transition hover:bg-[#087f9c] cursor-pointer"
      >
        <Sparkles className="h-5 w-5" />
        <span>AI Assistant</span>
      </button>

      {isOpen && (
        <div className="fixed inset-0 z-50 flex items-center justify-center p-3 sm:p-6">
          {/* Backdrop */}
          <div
            className="fixed inset-0 bg-slate-900/50 backdrop-blur-sm transition-opacity"
            onClick={() => setIsOpen(false)}
            aria-hidden="true"
          />

          {/* Modal */}
          <div
            className="relative flex h-[620px] max-h-[92vh] w-full max-w-4xl overflow-hidden rounded-2xl bg-white shadow-xl"
            role="dialog"
            aria-modal="true"
            aria-labelledby="ai-chat-title"
          >
            {/* Sidebar: chat history */}
            <aside className="hidden w-64 flex-col border-r border-slate-200 bg-slate-50 md:flex">
              <div className="flex items-center justify-between px-4 py-4">
                <h4 className="text-sm font-semibold text-slate-900">
                  Chat history
                </h4>
              </div>
              <div className="px-4 pb-3">
                <button
                  type="button"
                  onClick={handleNewChat}
                  className="flex w-full items-center justify-center gap-2 rounded-lg bg-[#0891B2] px-3 py-2.5 text-sm font-semibold text-white transition hover:bg-[#087f9c] cursor-pointer"
                >
                  <Plus className="h-4 w-4" />
                  <span>New chat</span>
                </button>
              </div>
              <div className="flex-1 space-y-1 overflow-y-auto px-2 pb-4">
                {conversations.map((c) => (
                  <button
                    key={c.id}
                    type="button"
                    onClick={() => setActiveId(c.id)}
                    className={`flex w-full items-center gap-2 rounded-lg px-3 py-2.5 text-left text-sm transition cursor-pointer ${
                      c.id === activeId
                        ? "bg-white font-semibold text-[#0891B2] shadow-sm"
                        : "text-slate-600 hover:bg-white/70"
                    }`}
                  >
                    <MessageSquare className="h-4 w-4 shrink-0" />
                    <span className="truncate">{c.title}</span>
                  </button>
                ))}
              </div>
            </aside>

            <section className="flex min-w-0 flex-1 flex-col">
              <div className="flex items-center justify-between border-b border-slate-200 px-5 py-4">
                <div className="flex items-center gap-2">
                  <Sparkles className="h-5 w-5 text-[#0891B2]" />
                  <h3
                    id="ai-chat-title"
                    className="text-base font-semibold text-slate-900"
                  >
                    {activeConversation?.title ?? "AI Assistant"}
                  </h3>
                </div>
                <button
                  type="button"
                  onClick={() => setIsOpen(false)}
                  className="rounded-md text-slate-400 transition hover:text-slate-600 cursor-pointer"
                  aria-label="Close chat"
                >
                  <X className="h-5 w-5" />
                </button>
              </div>

              <div className="flex-1 space-y-4 overflow-y-auto px-5 py-5">
                {activeConversation?.messages.length === 0 && (
                  <div className="flex h-full flex-col items-center justify-center text-center text-sm text-slate-500">
                    <Sparkles className="mb-2 h-8 w-8 text-[#0891B2]" />
                    <p className="font-semibold text-slate-700">
                      Ask for a service and a time.
                    </p>
                    <p>Example: "Haircut Saturday morning, under 200 lei".</p>
                  </div>
                )}

                {activeConversation?.messages.map((m) => (
                  <div
                    key={m.id}
                    className={`flex ${
                      m.role === "user" ? "justify-end" : "justify-start"
                    }`}
                  >
                    <div
                      className={`max-w-[85%] space-y-3 rounded-2xl px-4 py-3 text-sm ${
                        m.role === "user"
                          ? "bg-[#0891B2] text-white"
                          : "bg-slate-100 text-slate-800"
                      }`}
                    >
                      <p>{m.text}</p>

                      {m.answer && (
                        <AiAnswer answer={m.answer} onSee={handleSee} />
                      )}
                    </div>
                  </div>
                ))}
                {isPending && (
                  <div className="flex justify-start">
                    <div className="rounded-2xl bg-slate-100 px-4 py-3 text-sm text-slate-500">
                      Thinking...
                    </div>
                  </div>
                )}
                <div ref={messagesEndRef} />
              </div>

              {/* Input */}
              <div className="border-t border-slate-200 px-5 py-4">
                <form
                  onSubmit={(e) => {
                    e.preventDefault();
                    handleSend();
                  }}
                  className="flex items-center gap-2"
                >
                  <input
                    type="text"
                    value={input}
                    onChange={(e) => setInput(e.target.value)}
                    placeholder="Describe the service and time you want..."
                    className="flex-1 rounded-lg border border-slate-200 px-4 py-2.5 text-sm text-slate-800 outline-none focus:border-[#0891B2]"
                  />
                  <button
                    type="submit"
                    className="flex items-center justify-center rounded-lg bg-[#0891B2] p-2.5 text-white transition hover:bg-[#087f9c] cursor-pointer"
                    aria-label="Send message"
                  >
                    <Send className="h-4 w-4" />
                  </button>
                </form>
              </div>
            </section>
          </div>
        </div>
      )}
    </>
  );
};

export default AiChatWidget;

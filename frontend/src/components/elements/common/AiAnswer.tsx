import { ArrowRight, Calendar, Clock, Tag } from "lucide-react";
import type {
  AiAnswer as AiAnswerType,
  AiHolidayItem,
  AiServiceItem,
  AiSlotItem,
  AiType,
} from "@/api/ai";

type AnyItem = AiServiceItem | AiSlotItem | AiHolidayItem;

type Props = {
  answer: AiAnswerType;
  onSee: (type: AiType, item: AnyItem) => void;
};

function SeeButton({ onClick }: { onClick: () => void }) {
  return (
    <button
      type="button"
      onClick={onClick}
      className="flex items-center gap-1.5 rounded-lg bg-[#0891B2] px-3 py-2 text-xs font-semibold text-white transition hover:bg-[#087f9c] cursor-pointer"
    >
      <span>See</span>
      <ArrowRight className="h-3.5 w-3.5" />
    </button>
  );
}

function ServiceCard({
  item,
  onSee,
}: {
  item: AiServiceItem;
  onSee: () => void;
}) {
  return (
    <div className="w-full rounded-xl border border-slate-200 bg-white p-4 text-slate-800 shadow-sm">
      <div className="flex items-center justify-between gap-3">
        <div>
          <p className="font-semibold">{item.name}</p>
          {item.category && (
            <p className="text-xs text-slate-500">{item.category}</p>
          )}
        </div>
        {item.price != null && (
          <span className="rounded-lg bg-cyan-50 px-2.5 py-1 text-xs font-semibold text-[#0891B2]">
            {item.price}$
          </span>
        )}
      </div>
      <div className="mt-3 flex flex-wrap items-center gap-3 text-xs text-slate-600">
        {item.date && (
          <span className="flex items-center gap-1.5">
            <Calendar className="h-3.5 w-3.5" />
            {item.date}
          </span>
        )}
        {item.time && (
          <span className="flex items-center gap-1.5">
            <Clock className="h-3.5 w-3.5" />
            {item.time}
          </span>
        )}
        {item.durationMinutes != null && (
          <span className="flex items-center gap-1.5">
            <Tag className="h-3.5 w-3.5" />
            {item.durationMinutes} min
          </span>
        )}
      </div>
      <div className="mt-4">
        <SeeButton onClick={onSee} />
      </div>
    </div>
  );
}

function SlotCard({ item, onSee }: { item: AiSlotItem; onSee: () => void }) {
  return (
    <div className="w-full rounded-xl border border-slate-200 bg-white p-4 text-slate-800 shadow-sm">
      <p className="font-semibold">{item.name}</p>
      <div className="mt-3 flex flex-wrap items-center gap-3 text-xs text-slate-600">
        <span className="flex items-center gap-1.5">
          <Calendar className="h-3.5 w-3.5" />
          {item.date}
        </span>
        <span className="flex items-center gap-1.5">
          <Clock className="h-3.5 w-3.5" />
          {item.time}
          {item.endTime ? ` – ${item.endTime}` : ""}
        </span>
        {item.durationMinutes != null && (
          <span className="flex items-center gap-1.5">
            <Tag className="h-3.5 w-3.5" />
            {item.durationMinutes} min
          </span>
        )}
      </div>
      <div className="mt-4">
        <SeeButton onClick={onSee} />
      </div>
    </div>
  );
}

function HolidayCard({
  item,
  onSee,
}: {
  item: AiHolidayItem;
  onSee: () => void;
}) {
  return (
    <div className="w-full rounded-xl border border-slate-200 bg-white p-4 text-slate-800 shadow-sm">
      <div className="flex items-center justify-between gap-3">
        <div>
          <p className="font-semibold">{item.name ?? "Holiday"}</p>
          <p className="text-xs text-slate-500">
            {item.reason ?? item.type ?? "Closed"}
          </p>
        </div>
        {item.type && (
          <span className="rounded-lg bg-amber-50 px-2.5 py-1 text-xs font-semibold text-amber-700">
            {item.type}
          </span>
        )}
      </div>
      <div className="mt-3 flex flex-wrap items-center gap-3 text-xs text-slate-600">
        {item.date && (
          <span className="flex items-center gap-1.5">
            <Calendar className="h-3.5 w-3.5" />
            {item.date}
          </span>
        )}
        {item.startTime && item.endTime && (
          <span className="flex items-center gap-1.5">
            <Clock className="h-3.5 w-3.5" />
            {item.startTime} – {item.endTime}
          </span>
        )}
      </div>
      <div className="mt-4">
        <SeeButton onClick={onSee} />
      </div>
    </div>
  );
}

export default function AiAnswer({ answer, onSee }: Props) {
  if (answer.data.length === 0) {
    return <p className="text-sm">{answer.note || "No suggestion."}</p>;
  }

  return (
    <div className="w-full space-y-3">
      {answer.data.map((item, i) => {
        if (answer.type === "service" || answer.type === "services") {
          const service = item as AiServiceItem;
          return (
            <ServiceCard
              key={`${service.serviceId}-${i}`}
              item={service}
              onSee={() => onSee(answer.type, item)}
            />
          );
        }
        if (answer.type === "appointments") {
          const slot = item as AiSlotItem;
          return (
            <SlotCard
              key={`${slot.serviceId}-${slot.date}-${slot.time}-${i}`}
              item={slot}
              onSee={() => onSee(answer.type, item)}
            />
          );
        }
        if (answer.type === "holidays") {
          const holiday = item as AiHolidayItem;
          return (
            <HolidayCard
              key={`${holiday.serviceId}-${holiday.date}-${i}`}
              item={holiday}
              onSee={() => onSee(answer.type, item)}
            />
          );
        }
        return null;
      })}
    </div>
  );
}

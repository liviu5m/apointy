import { getAppointmentByUserId } from "@/api/appointment";
import { stripePromise } from "@/lib/stripe";
import type { Appointment } from "@/lib/Types";
import {
  Elements,
  PaymentElement,
  useElements,
  useStripe,
} from "@stripe/react-stripe-js";
import { useQuery } from "@tanstack/react-query";
import { useEffect, useState } from "react";

type Props = {
  appointmentId: number;
  clientSecret: string;
  amount: number; // cents
  onConfirmed: () => void;
  onFailed: () => void;
  onClose: () => void;
};

const PaymentModal = (props: Props) => (
  <div className="fixed inset-0 z-50 flex items-center justify-center bg-slate-900/50 p-4">
    <div className="w-full max-w-md rounded-xl bg-white p-6 shadow-xl">
      <h2 className="text-xl font-semibold mb-1">Payment</h2>
      <p className="text-sm text-slate-500 mb-4">
        Total:{" "}
        <span className="font-semibold text-slate-900">
          ${(props.amount / 100).toFixed(2)}
        </span>
      </p>
      <Elements
        stripe={stripePromise}
        options={{ clientSecret: props.clientSecret }}
      >
        <PaymentForm {...props} />
      </Elements>
    </div>
  </div>
);

const PaymentForm = ({
  appointmentId,
  onConfirmed,
  onFailed,
  onClose,
}: Props) => {
  const stripe = useStripe();
  const elements = useElements();
  const [error, setError] = useState<string | null>(null);
  const [paying, setPaying] = useState(false);
  const [paid, setPaid] = useState(false);

  // Poll the booking until the webhook changes it.
  const { data: appointments } = useQuery({
    queryKey: ["payment-status", appointmentId],
    queryFn: getAppointmentByUserId,
    enabled: paid,
    refetchInterval: 1500,
  });

  useEffect(() => {
    if (!paid || !appointments) return;
    const found = appointments.find((a: Appointment) => a.id === appointmentId);
    if (found?.status === "CONFIRMED") onConfirmed();
    else if (found?.status === "CANCELLED") onFailed();
  }, [appointments, paid]);

  const handlePay = async () => {
    if (!stripe || !elements) return;
    setPaying(true);
    setError(null);

    const { error, paymentIntent } = await stripe.confirmPayment({
      elements,
      confirmParams: {
        return_url: `${window.location.origin}/customer/appointments`,
      },
      redirect: "if_required",
    });

    if (error) {
      // A declined card cancels the booking on the backend. Wait, then check.
      await new Promise((r) => setTimeout(r, 1500));
      try {
        const list = await getAppointmentByUserId();
        const found = list.find((a: Appointment) => a.id === appointmentId);
        if (found?.status === "CANCELLED") {
          onFailed();
          return;
        }
      } catch {
        // ignore, show the Stripe error
      }
      setError(error.message ?? "Payment failed");
      setPaying(false);
      return;
    }

    if (
      paymentIntent?.status === "succeeded" ||
      paymentIntent?.status === "processing"
    ) {
      setPaid(true);
    }
    setPaying(false);
  };

  return (
    <div>
      <PaymentElement />
      {error && <p className="mt-3 text-sm text-red-600">{error}</p>}
      <div className="mt-4 flex gap-3">
        <button
          onClick={onClose}
          disabled={paying || paid}
          className="flex-1 px-4 py-2.5 rounded-lg border border-slate-300 text-slate-700 font-medium cursor-pointer disabled:opacity-50"
        >
          Cancel
        </button>
        <button
          onClick={handlePay}
          disabled={!stripe || paying || paid}
          className="flex-1 px-4 py-2.5 rounded-lg bg-cyan-600 text-white font-semibold cursor-pointer hover:bg-cyan-700 disabled:opacity-50"
        >
          {paying ? "Paying..." : paid ? "Confirming..." : "Pay"}
        </button>
      </div>
    </div>
  );
};

export default PaymentModal;

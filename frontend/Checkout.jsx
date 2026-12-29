import React, { useRef } from "react";

function loadCheckout() {
  if (window.Razorpay) return Promise.resolve();
  return new Promise((resolve, reject) => {
    const script = document.createElement("script");
    script.src = "https://checkout.razorpay.com/v1/checkout.js";
    script.onload = resolve;
    script.onerror = () =>
      reject(new Error("Could not load Razorpay. Check your connection."));
    document.head.appendChild(script);
  });
}

export default function Checkout({ api, path, refresh, run, amount }) {
  const key = useRef(null);
  const button = useRef(null);
  async function pay() {
    await loadCheckout();
    if (!button.current) return;
    key.current ??= crypto.randomUUID();
    const order = await api(path + "/payments/order", {
      method: "POST",
      key: key.current,
    });
    if (!button.current) return;
    if (!order.orderId || order.state !== "OPEN") {
      refresh("Check the latest payment status before trying again.");
      return;
    }
    const result = await new Promise((resolve) => {
      const checkout = new window.Razorpay({
        ...order.checkoutOptions,
        key: order.keyId,
        order_id: order.orderId,
        currency: order.currency,
        amount: order.amountPaise,
        name: "EVMS",
        handler: resolve,
        modal: { ondismiss: () => resolve(null) },
      });
      checkout.open();
    });
    if (!result) {
      refresh("Checkout closed. Review your balance before retrying.");
      return;
    }
    try {
      const detail = await api(path + "/payments/verify", {
        body: {
          receipt: order.receipt,
          paymentId: result.razorpay_payment_id,
          signature: result.razorpay_signature,
        },
      });
      refresh(
        "Payment status · " + detail.status.replaceAll("_", " ").toLowerCase(),
      );
    } catch {
      refresh(
        "Payment could not be confirmed. Check payment history and your bank before paying again.",
      );
    }
  }
  return (
    <button ref={button} className="btn btn-success" onClick={() => run(pay)}>
      Pay {amount}
    </button>
  );
}

export function paymentKey() {
  const bytes = crypto.getRandomValues(new Uint8Array(16));
  return Array.from(bytes, byte => byte.toString(16).padStart(2, '0')).join('');
}

export function paymentAttempt(pending, operation, payload) {
  const fingerprint = JSON.stringify([operation, payload]);
  if (!pending.has(fingerprint)) pending.set(fingerprint, paymentKey());
  return {
    idempotencyKey: pending.get(fingerprint),
    complete: () => pending.delete(fingerprint),
  };
}

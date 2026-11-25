import { ReceiptText } from 'lucide-react';

export default function EmptyActivity({ title, description, children }) {
  return (
    <div className="empty-state">
      <ReceiptText aria-hidden="true" size={24} />
      <p className="empty-state-title">{title}</p>
      {description && <p className="empty-state-description">{description}</p>}
      {children}
    </div>
  );
}

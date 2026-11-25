export default function Pagination({ page, totalPages, onPageChange, busy = false }) {
  if (totalPages <= 1 && page === 0) return null;

  return (
    <nav className="pagination" aria-label="Results pages">
      <button type="button" className="pagination-btn" disabled={busy || page === 0} onClick={() => onPageChange(page - 1)}>
        Previous
      </button>
      <span className="pagination-info">{totalPages > page ? `Page ${page + 1} of ${totalPages}` : `Page ${page + 1}`}</span>
      <button type="button" className="pagination-btn" disabled={busy || page >= totalPages - 1} onClick={() => onPageChange(page + 1)}>
        Next
      </button>
    </nav>
  );
}

export default function AdminPage({ title, description, loading = false, children }) {
  if (loading) {
    return (
      <div className="loading-page" style={{ minHeight: '50vh' }}>
        <div className="spinner" style={{ width: 40, height: 40 }}></div>
      </div>
    );
  }

  return (
    <div className="fade-in">
      <div className="page-header">
        <div>
          <h1 className="page-title">{title}</h1>
          <p className="page-subtitle">{description}</p>
        </div>
      </div>
      {children}
    </div>
  );
}

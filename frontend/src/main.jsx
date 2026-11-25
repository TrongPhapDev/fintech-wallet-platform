import React from 'react';
import ReactDOM from 'react-dom/client';
import App from './App';
import RequestLoading from './components/RequestLoading';

ReactDOM.createRoot(document.getElementById('root')).render(
  <React.StrictMode>
    <RequestLoading>
      <App />
    </RequestLoading>
  </React.StrictMode>
);

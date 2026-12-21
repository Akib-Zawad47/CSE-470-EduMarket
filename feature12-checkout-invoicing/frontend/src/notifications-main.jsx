import React from 'react';
import ReactDOM from 'react-dom/client';
import NotificationCenter from './components/NotificationCenter.jsx';

// Feature 14 stand-alone page: open http://localhost:5173/notifications.html
// (lets Feature 14 run without editing the existing App.jsx)
ReactDOM.createRoot(document.getElementById('root')).render(
  <React.StrictMode>
    <NotificationCenter />
  </React.StrictMode>
);

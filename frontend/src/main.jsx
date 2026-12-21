import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import { API_BASE_URL } from './services/apiClient'
import { getStoredToken } from './services/authService'
import './index.css'
import App from './App.jsx'

const originalFetch = window.fetch.bind(window)
window.fetch = (input, init = {}) => {
  const url =
    typeof input === 'string'
      ? input
      : input instanceof URL
        ? input.href
        : input.url

  const isBackendApi = url === API_BASE_URL || url.startsWith(`${API_BASE_URL}/`)
  const isPublicAuth =
    url.startsWith(`${API_BASE_URL}/api/auth/login`) ||
    url.startsWith(`${API_BASE_URL}/api/auth/register`)

  if (isBackendApi && !isPublicAuth) {
    const token = getStoredToken()
    if (token) {
      const headers = new Headers(
        init.headers || (input instanceof Request ? input.headers : undefined)
      )
      if (!headers.has('Authorization')) {
        headers.set('Authorization', `Bearer ${token}`)
      }
      return originalFetch(input, { ...init, headers })
    }
  }

  return originalFetch(input, init)
}

createRoot(document.getElementById('root')).render(
  <StrictMode>
    <App />
  </StrictMode>,
)
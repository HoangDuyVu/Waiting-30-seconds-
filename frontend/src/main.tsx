import { StrictMode } from 'react';
import { createRoot } from 'react-dom/client';
// Inter: the open font closest to Apple's SF Pro (which may not be bundled). iPhones use their own SF Pro first.
import '@fontsource-variable/inter/wght.css';
import '@fontsource-variable/baloo-2/wght.css';
import App from './App';
import './index.css';

createRoot(document.getElementById('root')!).render(
  <StrictMode>
    <App />
  </StrictMode>,
);

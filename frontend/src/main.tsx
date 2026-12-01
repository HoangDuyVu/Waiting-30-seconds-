import { StrictMode } from 'react';
import { createRoot } from 'react-dom/client';
// Inter: the open font closest to Apple's SF Pro (which may not be bundled). iPhones use their own SF Pro first.
import '@fontsource-variable/inter/wght.css';
import '@fontsource-variable/baloo-2/wght.css';
import App from './App';
import './index.css';

/**
 * Keeps the app the size of what is visible. On phones the keyboard covers part of the screen without resizing the
 * page (iOS), and the browser then scrolls the whole page to show the text box, which pushes a chat's header off the
 * top. Sizing the app to the visual viewport and keeping the page at the top keeps the header in place.
 */
function fitToKeyboard() {
  const vv = window.visualViewport;
  if (!vv) return;
  const fit = () => {
    document.documentElement.style.setProperty('--app-h', `${Math.round(vv.height)}px`);
    if (window.scrollY !== 0) window.scrollTo(0, 0);
  };
  vv.addEventListener('resize', fit);
  vv.addEventListener('scroll', fit);
  fit();
}
fitToKeyboard();

createRoot(document.getElementById('root')!).render(
  <StrictMode>
    <App />
  </StrictMode>,
);

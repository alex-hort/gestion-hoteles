import React from "react";
import ReactDOM from "react-dom/client";
import { BrowserRouter } from "react-router-dom";
import "./index.css";
import App from "./App.jsx";
import { NotificacionesProvider } from "./components/Notificaciones.jsx";
import { SesionProvider } from "./auth/Sesion.jsx";

ReactDOM.createRoot(document.getElementById("root")).render(
  <React.StrictMode>
    <BrowserRouter>
      <SesionProvider>
        <NotificacionesProvider>
          <App />
        </NotificacionesProvider>
      </SesionProvider>
    </BrowserRouter>
  </React.StrictMode>
);

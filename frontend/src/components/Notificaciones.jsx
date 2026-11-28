import { createContext, useCallback, useContext, useState } from "react";

const Contexto = createContext(null);

/** Mensajes de éxito/error visibles para el usuario (criterio: "mostrar si la operación fue exitosa"). */
export function NotificacionesProvider({ children }) {
  const [mensajes, setMensajes] = useState([]);

  const quitar = useCallback((id) => setMensajes((m) => m.filter((x) => x.id !== id)), []);

  const notificar = useCallback(
    (tipo, texto) => {
      const id = Date.now() + Math.random();
      setMensajes((m) => [...m, { id, tipo, texto }]);
      setTimeout(() => quitar(id), 5000);
    },
    [quitar]
  );

  return (
    <Contexto.Provider value={notificar}>
      {children}
      <div className="mensajes-flotantes">
        {mensajes.map((m) => (
          <div key={m.id} className={`mensaje ${m.tipo}`} role="alert">
            <span>{m.tipo === "exito" ? "✅ " : "⚠️ "}{m.texto}</span>
            <button aria-label="Cerrar" onClick={() => quitar(m.id)}>×</button>
          </div>
        ))}
      </div>
    </Contexto.Provider>
  );
}

export function useNotificar() {
  return useContext(Contexto);
}

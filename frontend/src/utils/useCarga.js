import { useCallback, useEffect, useState } from "react";
import { extraerError } from "../api/cliente";

/** Ejecuta una función asíncrona al montar y expone { datos, cargando, error, recargar }. */
export default function useCarga(funcion, valorInicial = null) {
  const [datos, setDatos] = useState(valorInicial);
  const [cargando, setCargando] = useState(true);
  const [error, setError] = useState(null);

  const recargar = useCallback(async () => {
    setCargando(true);
    setError(null);
    try {
      setDatos(await funcion());
    } catch (e) {
      setError(extraerError(e).mensaje);
    } finally {
      setCargando(false);
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  useEffect(() => {
    recargar();
  }, [recargar]);

  return { datos, cargando, error, recargar };
}

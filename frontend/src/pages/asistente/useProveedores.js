import { useEffect, useState } from "react";
import { iaApi } from "../../api/servicios";

export default function useProveedores() {
  const [info, setInfo] = useState({ disponibles: [], porDefecto: "" });
  const [proveedor, setProveedor] = useState("");
  useEffect(() => {
    iaApi.proveedores().then((i) => { setInfo(i); setProveedor(i.porDefecto); }).catch(() => {});
  }, []);
  return { info, proveedor, setProveedor };
}

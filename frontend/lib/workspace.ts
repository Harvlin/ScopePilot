const ALPHABET = "0123456789ABCDEFGHJKMNPQRSTVWXYZ";
const BODY_LENGTH = 25;
export const WORKSPACE_STORAGE_KEY = "sp.workspace";

export function formatCode(body: string): string {
  return `SP-${body.match(/.{1,5}/g)!.join("-")}`;
}

export function generateCode(): string {
  // 256 is a multiple of 32, so the modulo introduces no bias.
  const bytes = crypto.getRandomValues(new Uint8Array(BODY_LENGTH));
  return formatCode(Array.from(bytes, (byte) => ALPHABET[byte % 32]).join(""));
}

/** Returns the canonical code, or null. Tolerates lowercase, spaces, missing dashes, O/I/L. */
export function parseCode(input: string): string | null {
  let value = input.toUpperCase().replace(/[\s-]/g, "");
  if (value.length === BODY_LENGTH + 2 && value.startsWith("SP")) value = value.slice(2);
  value = value.replace(/O/g, "0").replace(/[IL]/g, "1");
  if (value.length !== BODY_LENGTH) return null;
  if (![...value].every((char) => ALPHABET.includes(char))) return null;
  return formatCode(value);
}

type Listener = () => void;
const listeners = new Set<Listener>();
let memoryCode: string | null = null;

export function readWorkspace(): string | null {
  try {
    const stored = localStorage.getItem(WORKSPACE_STORAGE_KEY);
    return stored ? parseCode(stored) : memoryCode;
  } catch {
    return memoryCode;
  }
}

export function writeWorkspace(code: string): void {
  memoryCode = code;
  try {
    localStorage.setItem(WORKSPACE_STORAGE_KEY, code);
  } catch {
    // Private mode or blocked storage: the code lives for this tab only.
  }
  listeners.forEach((listener) => listener());
}

export function clearWorkspace(): void {
  memoryCode = null;
  try {
    localStorage.removeItem(WORKSPACE_STORAGE_KEY);
  } catch {
    // Nothing stored.
  }
  listeners.forEach((listener) => listener());
}

export function ensureWorkspace(): string {
  const existing = readWorkspace();
  if (existing) return existing;
  const created = generateCode();
  writeWorkspace(created);
  return created;
}

export function subscribeWorkspace(listener: Listener): () => void {
  listeners.add(listener);
  window.addEventListener("storage", listener);
  return () => {
    listeners.delete(listener);
    window.removeEventListener("storage", listener);
  };
}

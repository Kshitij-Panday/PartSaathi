import { createContext, useContext, useEffect, useState } from "react";
import { IS_JUDGE_MODE } from "../config/appMode.js";
import Button from "../components/common/Button.jsx";
import { apiRequest, setAccount } from "../services/apiClient.js";
import "./account.css";

const Account = createContext(null);
export const useAccount = () => useContext(Account);
const tools = IS_JUDGE_MODE ? [] : ["api-testing"];
const pages = {
  buyer: ["dashboard", "new-sos", "active", "history", "inventory-search", "ocr-spike", ...tools],
  supplier: ["inventory", "inbox", "seller-console", "inventory-search", ...tools],
  technician: ["inventory-search"],
};

export default function AccountGate({ children }) {
  const [user, setUser] = useState(undefined);
  const [register, setRegister] = useState(false);
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);

  function changeUser(next) {
    if (next) {
      let saved;
      try { saved = sessionStorage.getItem("workspace:" + next.username); }
      catch { /* Storage is optional. */ }
      if (next.workspaces?.includes(saved)) next = { ...next, role: saved };
    }
    setAccount(next?.username, next?.role);
    setUser(next);
    setRegister(false);
    setError("");
  }

  function switchWorkspace(role) {
    if (!user.workspaces?.includes(role) || role === user.role) return;
    try { sessionStorage.setItem("workspace:" + user.username, role); }
    catch { /* The current tab can still switch without persistence. */ }
    window.location.hash = pages[role][0];
    setAccount(user.username, role);
    setUser({ ...user, role });
    setError("");
  }

  useEffect(() => {
    function expire() {
      changeUser(null);
      setError("Your session changed or expired. Please sign in again.");
    }
    window.addEventListener("account-expired", expire);
    apiRequest("/auth/me").then(({ data }) => changeUser(data)).catch((err) => {
      changeUser(null);
      if (err.status !== 401) setError(err.message);
    });
    return () => window.removeEventListener("account-expired", expire);
  }, []);

  async function submit(event) {
    event.preventDefault();
    const body = Object.fromEntries(new FormData(event.currentTarget));
    setBusy(true);
    setError("");
    try {
      const result = await apiRequest(register ? "/auth/register" : "/auth/login", {
        method: "POST", body,
      });
      changeUser(result.data);
    } catch (err) {
      setError(err.status === 401 ? "Incorrect username or password."
        : err.status === 403 ? "This request is not allowed. Refresh and try again."
        : err.status === 429 ? "Too many attempts. Try again in a minute." : err.message);
    } finally {
      setBusy(false);
    }
  }

  async function logout() {
    try {
      await apiRequest("/auth/logout", { method: "POST" });
      window.location.hash = "";
      changeUser(null);
    } catch (err) {
      if (err.status !== 401) setError("Sign out failed. Check your connection and try again.");
    }
  }

  if (user === undefined) return <main className="account-screen">Checking your session…</main>;
  if (user) return (
    <Account.Provider key={user.role} value={{ ...user, switchWorkspace, pages: pages[user.role], logout, error }}>
      {children}
    </Account.Provider>
  );
  return (
    <main className="account-screen">
      <form className="account-form card stack" onSubmit={submit} key={String(register)}>
        <strong className="account-brand">PartSaathi</strong>
        <h1>{register ? "Create your account" : "Sign in"}</h1>
        <p className="card-subtitle">Find spare parts, respond to requests and review substitutes.</p>
        {register && <p className="field-hint">Buy and supply parts with one account. Switch workspaces anytime.</p>}
        <label>Username
          <input required className="input" name="username" autoComplete="username" minLength={3} maxLength={32} />
        </label>
        {register && (
          <fieldset className="account-contacts">
            <legend>Contact details <span>(optional)</span></legend>
            <label>Email address
              <input className="input" type="email" name="email" autoComplete="email"
                maxLength={254} placeholder="name@example.com" />
            </label>
            <label>Mobile number
              <input className="input" type="tel" name="mobile" autoComplete="tel"
                maxLength={32} placeholder="+91 98765 43210" aria-describedby="mobile-help" />
            </label>
            <p id="mobile-help" className="field-hint">Include + and the country code. Use 8–15 digits in total.</p>
          </fieldset>
        )}
        <label>Password
          <input required className="input" name="password" type="password"
            autoComplete={register ? "new-password" : "current-password"}
            minLength={register ? 15 : 1} maxLength={128} />
        </label>
        {register && <p className="card-subtitle">Use at least 15 characters for your password.</p>}
        {error && <p role="alert" className="alert alert-error">{error}</p>}
        <Button type="submit" loading={busy}>{register ? "Register" : "Sign in"}</Button>
        <Button disabled={busy} variant="secondary" onClick={() => {
          setRegister(!register);
          setError("");
        }}>{register ? "Back to sign in" : "Create account"}</Button>
      </form>
    </main>
  );
}

export function Assignment({ id }) {
  const [name, setName] = useState("");
  const [assigned, setAssigned] = useState("");
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(true);
  const path = "/sos/" + id + "/technician";
  useEffect(() => {
    apiRequest(path).then(({ data }) => setAssigned(data?.technician || ""))
      .catch(err => setError(err.message)).finally(() => setBusy(false));
  }, [path]);
  async function update(username) {
    setBusy(true);
    setError("");
    try {
      const { data } = await apiRequest(path, { method: "PUT", body: { username } });
      setAssigned(data.technician);
      setName("");
    } catch (err) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  }
  return (
    <section className="card stack">
      <h2 className="card-title">Substitute review · SOS #{id}</h2>
      <p className="card-subtitle">{assigned ? "Assigned to @" + assigned : "No technician assigned"}. Share this SOS number with the reviewer. Access lasts 24 hours or until acceptance or removal.</p>
      <div className="row">
        <input className="input" aria-label="Technician username" placeholder="Technician username"
          value={name} onChange={e => setName(e.target.value)} />
        <Button disabled={busy || !name.trim()} onClick={() => update(name.trim())}>Assign</Button>
        {assigned && <Button disabled={busy} variant="secondary" onClick={() => update("")}>Remove</Button>}
      </div>
      {error && <p role="alert">{error}</p>}
    </section>
  );
}

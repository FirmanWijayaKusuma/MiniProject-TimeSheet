import { useState } from "react";
import { LoginApiError, login, type CurrentUser } from "../api/auth";
import "./LoginPage.css";

interface LoginPageProps {
  initialError?: string | null;
  onLogin: (user: CurrentUser) => void;
}

function LoginPage({ initialError, onLogin }: LoginPageProps) {
  const [isSubmitting, setIsSubmitting] = useState(false);
  const [errorMessage, setErrorMessage] = useState<string | null>(initialError ?? null);

  async function handleLogin(email: string, password: string) {
    setIsSubmitting(true);
    setErrorMessage(null);

    try {
      onLogin(await login(email, password));
    } catch (error) {
      setErrorMessage(
        error instanceof LoginApiError
          ? error.message
          : "Server tidak dapat dijangkau. Coba lagi.",
      );
    } finally {
      setIsSubmitting(false);
    }
  }

  return (
    <main className="login-page">
      <section className="login-card" aria-labelledby="login-title">
        <div className="login-brand">
          <span className="brand-mark" aria-hidden="true">i</span>
          <span>Initimesheet</span>
        </div>
        <h1 id="login-title">Masuk</h1>
        <form
          className="login-fields"
          onSubmit={(event) => {
            event.preventDefault();
            const formData = new FormData(event.currentTarget);
            void handleLogin(
              String(formData.get("email") ?? ""),
              String(formData.get("password") ?? ""),
            );
          }}
        >
          <div className="field">
            <label htmlFor="login-email">Email</label>
            <input
              id="login-email"
              name="email"
              type="email"
              autoComplete="username"
              placeholder="nama@contoh.com"
              required
              disabled={isSubmitting}
            />
          </div>

          <div className="field">
            <label htmlFor="login-password">Kata sandi</label>
            <input
              id="login-password"
              name="password"
              type="password"
              autoComplete="current-password"
              placeholder="Masukkan kata sandi"
              required
              disabled={isSubmitting}
            />
          </div>

          {errorMessage && (
            <p className="form-message form-message-error" role="alert">
              {errorMessage}
            </p>
          )}

          <button className="primary-button" type="submit" disabled={isSubmitting}>
            {isSubmitting ? "Memproses..." : "Masuk"}
          </button>
        </form>
      </section>
    </main>
  );
}

export default LoginPage;

import { useCallback, useEffect, useState } from "react";
import { ApiError, apiRequest } from "./api/http";
import { getCurrentUser, type CurrentUser, LoginApiError } from "./api/auth";
import LoginPage from "./pages/LoginPage";
import Workspace from "./layouts/Workspace";

function App() {
  const [currentUser, setCurrentUser] = useState<CurrentUser | null>(null);
  const [isCheckingSession, setIsCheckingSession] = useState(true);
  const [sessionError, setSessionError] = useState<string | null>(null);
  const [logoutError, setLogoutError] = useState<string | null>(null);
  const handleSessionExpired = useCallback(() => setCurrentUser(null), []);

  useEffect(() => {
    let active = true;

    getCurrentUser()
      .then((user) => {
        if (active) {
          setCurrentUser(user);
        }
      })
      .catch((error: unknown) => {
        if (active) {
          setSessionError(
            error instanceof LoginApiError
              ? error.message
              : "Server tidak dapat dijangkau. Coba lagi.",
          );
        }
      })
      .finally(() => {
        if (active) {
          setIsCheckingSession(false);
        }
      });

    return () => {
      active = false;
    };
  }, []);

  async function handleLogout() {
    setLogoutError(null);
    try {
      await apiRequest("/api/auth/logout", { method: "POST" });
      setCurrentUser(null);
    } catch (error) {
      if (error instanceof ApiError && error.status === 401) {
        setCurrentUser(null);
        return;
      }
      setLogoutError(
        error instanceof Error ? error.message : "Logout gagal. Coba lagi.",
      );
    }
  }

  if (isCheckingSession) {
    return (
      <main className="login-page">
        <section className="login-card" role="status">
          <div className="login-brand">
            <span className="brand-mark" aria-hidden="true">i</span>
            <span>Initimesheet</span>
          </div>
          <p>Memeriksa sesi...</p>
        </section>
      </main>
    );
  }

  if (!currentUser) {
    return (
      <LoginPage
        initialError={sessionError}
        onLogin={(user) => {
          setSessionError(null);
          setCurrentUser(user);
        }}
      />
    );
  }

  return (
    <Workspace
      user={currentUser}
      logoutError={logoutError}
      onLogout={handleLogout}
      onSessionExpired={handleSessionExpired}
      onCurrentUserChange={setCurrentUser}
    />
  );
}

export default App;

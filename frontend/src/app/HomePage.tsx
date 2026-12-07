import { useAuthState } from '../features/auth';

/** Placeholder start page for signed-in staff; business areas arrive with later modules. */
export function HomePage() {
  const { session } = useAuthState();
  return (
    <section>
      <h1 className="text-cocoa-900 text-2xl font-bold">Welcome, {session?.user.fullName}</h1>
      <p className="text-cocoa-700 mt-2">
        You are signed in as {session?.user.role.name}. Branch and admin screens are added in the
        next modules.
      </p>
    </section>
  );
}

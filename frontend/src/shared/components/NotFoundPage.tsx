import { Link } from 'react-router';

export function NotFoundPage() {
  return (
    <section className="mx-auto max-w-xl text-center" aria-labelledby="not-found-heading">
      <p className="text-crust-500 text-6xl font-bold">404</p>
      <h1 id="not-found-heading" className="mt-2 text-2xl font-semibold">
        Page not found
      </h1>
      <p className="text-cocoa-700 mt-2">The page you are looking for does not exist.</p>
      <Link
        to="/status"
        className="text-crust-600 mt-6 inline-block font-medium underline underline-offset-4"
      >
        Go to system status
      </Link>
    </section>
  );
}

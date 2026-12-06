import { formatDateTimeIst } from '../../../shared/lib/dates';
import { useSystemInfoQuery } from '../hooks/useSystemInfoQuery';

/** Shows whether the frontend can reach the backend (GET /api/v1/system/info). */
export function StatusPage() {
  const { data, error, isPending, isFetching, refetch } = useSystemInfoQuery();

  return (
    <section className="mx-auto max-w-xl" aria-labelledby="status-heading">
      <h1 id="status-heading" className="text-cocoa-900 mb-6 text-2xl font-semibold">
        System status
      </h1>

      {isPending && (
        <p role="status" className="text-cocoa-700">
          Checking the backend…
        </p>
      )}

      {error && (
        <div role="alert" className="border-berry-600 bg-berry-50 rounded-xl border p-5">
          <p className="text-berry-600 font-semibold">Backend unreachable</p>
          <p className="text-cocoa-800 mt-1">{error.message}</p>
          <dl className="text-cocoa-700 mt-3 grid grid-cols-[auto_1fr] gap-x-4 gap-y-1 text-sm">
            <dt>Code</dt>
            <dd className="font-mono">{error.code}</dd>
            {error.traceId && (
              <>
                <dt>Trace ID</dt>
                <dd className="font-mono break-all">{error.traceId}</dd>
              </>
            )}
          </dl>
        </div>
      )}

      {data && (
        <div className="border-cream-200 rounded-xl border bg-white p-5 shadow-sm">
          <p className="bg-pistachio-50 text-pistachio-600 inline-flex items-center gap-2 rounded-full px-3 py-1 text-sm font-medium">
            <span aria-hidden="true" className="bg-pistachio-600 h-2 w-2 rounded-full" />
            Backend reachable
          </p>
          <dl className="mt-4 grid grid-cols-[auto_1fr] gap-x-6 gap-y-2">
            <dt className="text-cocoa-700">Application</dt>
            <dd className="font-medium">{data.applicationName}</dd>
            <dt className="text-cocoa-700">Version</dt>
            <dd className="font-mono">{data.version}</dd>
            <dt className="text-cocoa-700">Server time (IST)</dt>
            <dd>{formatDateTimeIst(data.serverTime)}</dd>
            <dt className="text-cocoa-700">Server time (UTC)</dt>
            <dd className="font-mono text-sm">{data.serverTime}</dd>
          </dl>
        </div>
      )}

      <button
        type="button"
        onClick={() => void refetch()}
        disabled={isFetching}
        className="bg-crust-500 hover:bg-crust-600 focus-visible:outline-crust-600 mt-6 rounded-lg px-4 py-2 font-medium text-white focus-visible:outline-2 focus-visible:outline-offset-2 disabled:opacity-60"
      >
        {isFetching ? 'Checking…' : 'Check again'}
      </button>
    </section>
  );
}

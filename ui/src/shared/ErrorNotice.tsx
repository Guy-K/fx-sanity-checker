import { ApiError } from "../api/client";

interface ErrorNoticeProps {
  error: Error;
  onRetry: () => void;
}

/** Says why a call failed. A request the service refused would be refused again, so no retry. */
export function ErrorNotice({ error, onRetry }: ErrorNoticeProps) {
  const refused = error instanceof ApiError && error.kind === "rejected";
  return (
    <div className="notice notice-fail" role="alert">
      <p>{error.message}</p>
      {!refused && (
        <button type="button" onClick={onRetry}>
          Try again
        </button>
      )}
    </div>
  );
}

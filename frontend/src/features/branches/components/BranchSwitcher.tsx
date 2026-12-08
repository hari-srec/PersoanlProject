import { useCurrentBranch } from '../hooks/useCurrentBranch';

/**
 * Header branch switcher (plan §5): shown when the caller can use more than one active branch; with one branch only
 * its name is shown; nothing without branches. The choice is remembered per staff member in localStorage.
 */
export function BranchSwitcher() {
  const { branches, branch, select } = useCurrentBranch();
  if (!branch) {
    return null;
  }
  if (branches.length === 1) {
    return (
      <span className="text-cocoa-700 text-sm" aria-label="Current branch">
        {branch.name} ({branch.code})
      </span>
    );
  }
  return (
    <label className="text-cocoa-700 flex items-center gap-2 text-sm">
      Branch
      <select
        className="border-crust-400 rounded-md border px-2 py-1"
        value={branch.id}
        onChange={(event) => select(Number(event.target.value))}
      >
        {branches.map((b) => (
          <option key={b.id} value={b.id}>
            {b.name} ({b.code})
          </option>
        ))}
      </select>
    </label>
  );
}

import type { BranchSummary } from '../../branches';

/** Checkbox list of the branches the caller may assign (ORG_ADMIN: active branches; managers: their own). */
export function BranchPicker({
  branches,
  selected,
  onChange,
  disabled = false,
}: {
  branches: BranchSummary[];
  selected: number[];
  onChange: (ids: number[]) => void;
  disabled?: boolean;
}) {
  return (
    <fieldset className="space-y-1">
      <legend className="text-cocoa-900 text-sm font-medium">Branches</legend>
      {branches.map((branch) => (
        <label key={branch.id} className="flex items-center gap-2 text-sm">
          <input
            type="checkbox"
            disabled={disabled}
            checked={selected.includes(branch.id)}
            onChange={(e) =>
              onChange(
                e.target.checked
                  ? [...selected, branch.id]
                  : selected.filter((id) => id !== branch.id),
              )
            }
          />
          {branch.name} ({branch.code})
        </label>
      ))}
    </fieldset>
  );
}

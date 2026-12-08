import type { Category, FoodType, HsnCode, StorageType } from '../types';
import { ALLERGENS, FOOD_TYPE_LABELS } from '../types';
import type { ProductInput } from '../api/catalogApi';

/** Controlled product inputs shared by "new product" and "product details". */
export function ProductFields({
  value,
  onChange,
  categories,
  hsnCodes,
  readOnly,
}: {
  value: ProductInput;
  onChange: (value: ProductInput) => void;
  categories: Category[];
  hsnCodes: HsnCode[];
  readOnly: boolean;
}) {
  const set = <K extends keyof ProductInput>(key: K, v: ProductInput[K]) =>
    onChange({ ...value, [key]: v });
  const input = 'border-crust-400 mt-1 w-full rounded-md border px-3 py-2';
  return (
    <div className="grid gap-3 sm:grid-cols-2">
      <label className="text-sm">
        Name
        <input
          className={input}
          readOnly={readOnly}
          value={value.name}
          onChange={(e) => set('name', e.target.value)}
        />
      </label>
      <label className="text-sm">
        Category
        <select
          className={input}
          disabled={readOnly}
          value={value.categoryId}
          onChange={(e) => set('categoryId', Number(e.target.value))}
        >
          <option value={0}>Choose…</option>
          {categories.map((c) => (
            <option key={c.id} value={c.id} disabled={!c.active}>
              {c.name}
            </option>
          ))}
        </select>
      </label>
      <label className="text-sm">
        HSN code
        <select
          className={input}
          disabled={readOnly}
          value={value.hsnCodeId}
          onChange={(e) => set('hsnCodeId', Number(e.target.value))}
        >
          <option value={0}>Choose…</option>
          {hsnCodes.map((h) => (
            <option key={h.id} value={h.id}>
              {h.code} – {h.description}
            </option>
          ))}
        </select>
      </label>
      <label className="text-sm">
        Food type
        <select
          className={input}
          disabled={readOnly}
          value={value.foodType}
          onChange={(e) => set('foodType', e.target.value as FoodType)}
        >
          {(Object.keys(FOOD_TYPE_LABELS) as FoodType[]).map((f) => (
            <option key={f} value={f}>
              {FOOD_TYPE_LABELS[f]}
            </option>
          ))}
        </select>
      </label>
      <label className="text-sm">
        Storage
        <select
          className={input}
          disabled={readOnly}
          value={value.storageType}
          onChange={(e) => set('storageType', e.target.value as StorageType)}
        >
          <option value="AMBIENT">Ambient</option>
          <option value="CHILLED">Chilled</option>
          <option value="FROZEN">Frozen</option>
        </select>
      </label>
      <label className="text-sm">
        Shelf life (hours)
        <input
          className={input}
          type="number"
          min={1}
          max={8760}
          readOnly={readOnly}
          value={value.defaultShelfLifeHours}
          onChange={(e) => set('defaultShelfLifeHours', Number(e.target.value))}
        />
      </label>
      <label className="text-sm sm:col-span-2">
        Description
        <textarea
          className={input}
          readOnly={readOnly}
          value={value.description ?? ''}
          onChange={(e) => set('description', e.target.value || null)}
        />
      </label>
      <fieldset className="text-sm sm:col-span-2">
        <legend>Allergens</legend>
        <div className="flex flex-wrap gap-3">
          {ALLERGENS.map((a) => (
            <label key={a} className="flex items-center gap-1">
              <input
                type="checkbox"
                disabled={readOnly}
                checked={value.allergens.includes(a)}
                onChange={(e) =>
                  set(
                    'allergens',
                    e.target.checked
                      ? [...value.allergens, a]
                      : value.allergens.filter((x) => x !== a),
                  )
                }
              />
              {a.replace('_', ' ').toLowerCase()}
            </label>
          ))}
        </div>
      </fieldset>
    </div>
  );
}

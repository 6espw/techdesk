import { useTheme } from '../theme/ThemeContext.jsx';
import Icon from './Icon.jsx';

const OPTIONS = [
  { value: 'light', icon: 'sun', label: 'Light theme' },
  { value: 'dark', icon: 'moon', label: 'Dark theme' },
  { value: 'system', icon: 'monitor', label: 'Use system theme' },
];

/** Light / dark / system selector (saved in this browser). */
export default function ThemeSwitch() {
  const { theme, setTheme } = useTheme();
  return (
    <div role="radiogroup" aria-label="Color theme" className="flex items-center rounded-md border border-line p-0.5">
      {OPTIONS.map((option) => (
        <button
          key={option.value}
          type="button"
          role="radio"
          aria-checked={theme === option.value}
          aria-label={option.label}
          title={option.label}
          onClick={() => setTheme(option.value)}
          className={`rounded p-1.5 transition-colors ${theme === option.value
            ? 'bg-primary-soft text-primary'
            : 'text-muted hover:bg-canvas hover:text-ink'}`}
        >
          <Icon name={option.icon} className="h-4 w-4" />
        </button>
      ))}
    </div>
  );
}

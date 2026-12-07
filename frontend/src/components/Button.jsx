import { Link } from 'react-router';
import Icon from './Icon.jsx';

const VARIANTS = {
  primary: 'bg-primary-solid text-white shadow-sm shadow-primary-solid/30 hover:bg-primary-solid-dark hover:shadow-md',
  secondary: 'border border-line bg-surface text-ink shadow-sm hover:border-primary/40 hover:bg-primary-soft/40',
  danger: 'bg-crimson-solid text-white shadow-sm hover:bg-crimson-solid-dark hover:shadow-md',
  ghost: 'text-muted hover:bg-primary-soft hover:text-primary',
};

const SIZES = {
  sm: 'h-9 px-3 text-sm',
  md: 'h-10 px-4.5 text-[15px]',
};

// eslint-disable-next-line react-refresh/only-export-components -- shared class helper
export function buttonClasses(variant = 'primary', size = 'md') {
  return `inline-flex items-center justify-center gap-1.5 whitespace-nowrap rounded-lg font-semibold transition-all duration-150 active:translate-y-px
    focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary
    disabled:cursor-not-allowed disabled:opacity-55 ${VARIANTS[variant]} ${SIZES[size]}`;
}

export default function Button({ variant, size, icon, children, className = '', ...props }) {
  return (
    <button type="button" className={`${buttonClasses(variant, size)} ${className}`} {...props}>
      {icon && <Icon name={icon} />}
      {children}
    </button>
  );
}

/** A router link that looks like a button. */
export function ButtonLink({ variant, size, icon, children, className = '', ...props }) {
  return (
    <Link className={`${buttonClasses(variant, size)} ${className}`} {...props}>
      {icon && <Icon name={icon} />}
      {children}
    </Link>
  );
}

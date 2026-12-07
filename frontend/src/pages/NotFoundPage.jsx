import { ButtonLink } from '../components/Button.jsx';
import { EmptyState } from '../components/States.jsx';

export default function NotFoundPage() {
  return (
    <EmptyState
      icon="search"
      title="Page not found"
      message="The address you opened does not exist."
      action={<ButtonLink to="/" variant="secondary">Go to start page</ButtonLink>}
    />
  );
}

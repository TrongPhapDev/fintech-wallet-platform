import { useState } from 'react';
import { useToast } from '../../components/Toast';
import { adminAPI } from '../../services/api';
import { userErrorMessage } from '../../services/userMessages';

export default function useAccountStatus() {
  const toast = useToast();
  const [actionLoading, setActionLoading] = useState(false);

  const toggleAccount = async (userId) => {
    setActionLoading(true);
    try {
      const { data: updatedUser } = await adminAPI.toggleUserStatus(userId);
      toast.success(
        updatedUser.isActive
          ? `User ${updatedUser.fullName} has been activated.`
          : `User ${updatedUser.fullName} has been suspended.`
      );
      return updatedUser;
    } catch (err) {
      console.error('Failed to toggle user status:', err);
      toast.error(userErrorMessage(err, 'We couldn’t change access for this account. Please try again.'));
      return null;
    } finally {
      setActionLoading(false);
    }
  };

  return { actionLoading, toggleAccount };
}

import { api } from '../api/client';

/**
 * Keep historical notifications intact while avoiding navigation to auctions that no longer exist publicly.
 */
export async function openAuctionFromNotification(auctionId, navigate, addToast) {
  try {
    await api.get(`/api/auctions/${auctionId}`);
    navigate(`/auctions/${auctionId}`);
    return true;
  } catch (error) {
    if (error?.status === 404) {
      addToast('This auction is no longer available. The notification remains in your history.', 'info');
    } else {
      addToast('Could not open this auction. Please check your connection and try again.', 'error');
    }
    return false;
  }
}

const PHOTO_SLOTS = {
  'iphone15-titanium': [1],
  'wireless-anc-headphones': [1],
  'tab-s9-fe-mint': [1],
  'hot-swappable-mechanical-keyboard': [1],
  'vintage-35mm-film-camera': [1],
  'landscape-oil-painting': [1],
  'antique-hardcover-book-set': [1],
  'tintin-collection': [1],
  'classic-analog-wristwatch': [1],
  'banarasi-kadwa': [1],
  'home-espresso-machine': [1],
  'handwoven-wool-rug': [1],
};

export function auctionSlug(auction) {
  const imageUrl = auction?.imageUrl || '';
  const seeded = imageUrl.match(/\/seed\/([^/]+)/i);
  if (seeded?.[1]) return seeded[1];
  const local = imageUrl.match(/\/auction-images\/(.+?)-[1-3]\.(?:jpe?g|png|webp)(?:$|\?)/i);
  if (local?.[1]) return local[1];
  return (auction?.title || 'auction-item')
    .toLowerCase()
    .normalize('NFKD')
    .replace(/[^a-z0-9]+/g, '-')
    .replace(/^-|-$/g, '');
}

export function auctionPhotoSources(auction) {
  const imageUrl = auction?.imageUrl || '';
  const slug = auctionSlug(auction);
  if (imageUrl.startsWith('/auction-images/')) {
    const extension = imageUrl.match(/\.([a-z0-9]+)(?:$|\?)/i)?.[1]?.toLowerCase() || 'jpg';
    const slots = PHOTO_SLOTS[slug] || [1];
    return slots.map((index) => `/auction-images/${slug}-${index}.${extension}`);
  }
  if (!imageUrl || imageUrl.includes('picsum.photos')) {
    const slots = PHOTO_SLOTS[slug] || [1];
    return slots.map((index) => `/auction-images/${slug}-${index}.jpg`);
  }
  return [imageUrl];
}

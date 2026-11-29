import { describe, expect, it } from 'vitest';
import { auctionPhotoSources, auctionSlug } from './auctionPhotos';

describe('auction photo asset resolution', () => {
  it('preserves the local asset extension for generated WebP/PNG images', () => {
    const lot = { title: 'Misty Terrace Landscape Oil Painting', imageUrl: '/auction-images/landscape-oil-painting-1.png' };
    expect(auctionSlug(lot)).toBe('landscape-oil-painting');
    expect(auctionPhotoSources(lot)).toEqual(['/auction-images/landscape-oil-painting-1.png']);
  });

  it('resolves PNG book imagery to the matching seeded slug', () => {
    const lot = { title: 'Antique Six-Volume Clothbound Anthology', imageUrl: '/auction-images/antique-hardcover-book-set-1.png' };
    expect(auctionSlug(lot)).toBe('antique-hardcover-book-set');
    expect(auctionPhotoSources(lot)).toEqual(['/auction-images/antique-hardcover-book-set-1.png']);
  });
});

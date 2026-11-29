import React, { useEffect, useMemo, useState } from 'react';
import AuctionPhoto from './AuctionPhoto';
import { auctionPhotoSources, auctionSlug } from '../auctionPhotos';

export default function AuctionGallery({ auction }) {
  const sources = useMemo(() => auctionPhotoSources(auction), [auction]);
  const [available, setAvailable] = useState([]);
  const [activeIndex, setActiveIndex] = useState(0);
  const [lightbox, setLightbox] = useState(false);
  const [photoCredits, setPhotoCredits] = useState([]);

  useEffect(() => {
    setAvailable([]);
    setActiveIndex(0);
    setLightbox(false);
  }, [auction?.id]);

  useEffect(() => {
    let active = true;
    fetch('/auction-images/photo-credits.json')
      .then((response) => response.ok ? response.json() : {})
      .then((credits) => { if (active) setPhotoCredits(credits[auctionSlug(auction)] || []); })
      .catch(() => {});
    return () => { active = false; };
  }, [auction?.id]);

  const activeFile = currentPhotoFile(sources, activeIndex);
  const credit = photoCredits.find((item) => item.file === activeFile) || null;

  useEffect(() => {
    if (!lightbox) return undefined;
    const onKeyDown = (event) => {
      if (event.key === 'Escape') setLightbox(false);
      if (event.key === 'ArrowRight') move(1);
      if (event.key === 'ArrowLeft') move(-1);
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [lightbox, available, activeIndex]);

  const move = (direction) => {
    const choices = available.length ? available : [activeIndex];
    const current = choices.indexOf(activeIndex);
    setActiveIndex(choices[(current + direction + choices.length) % choices.length]);
  };

  const markAvailable = (index) => setAvailable((current) => current.includes(index) ? current : [...current, index]);
  const currentSource = sources[activeIndex] || sources[0];

  return (
    <>
      <div className="auction-gallery glass detail-media">
        <AuctionPhoto
          auction={auction}
          src={currentSource}
          className="auction-gallery__main"
          eager
          onClick={() => setLightbox(true)}
          onLoad={() => markAvailable(activeIndex)}
          onError={() => setAvailable((current) => current.filter((index) => index !== activeIndex))}
        />
        {available.length > 1 && (
          <div className="auction-gallery__thumbnails" aria-label="More item photos">
            {available.map((index) => (
              <button
                type="button"
                className={`auction-gallery__thumb${index === activeIndex ? ' is-active' : ''}`}
                key={`thumb-${index}-${sources[index] || ''}`}
                onClick={() => setActiveIndex(index)}
                aria-label={`Show photo ${index + 1}`}
                aria-pressed={index === activeIndex}
              >
                {sources[index] && <img src={sources[index]} alt="" />}
              </button>
            ))}
          </div>
        )}
        {sources.map((source, index) => (index !== activeIndex && source) ? (
          <img key={`preload-${index}-${source}`} className="auction-gallery__preload" src={source} alt="" onLoad={() => markAvailable(index)} onError={() => {}} />
        ) : null)}
      </div>
      {credit && <small className="auction-gallery__credit">Photo by <a href={credit.photographerUrl || credit.sourceUrl} target="_blank" rel="noreferrer">{credit.photographer}</a> · <a href={credit.sourceUrl} target="_blank" rel="noreferrer">{credit.sourceName || 'Wikimedia Commons'}</a> · <a href={credit.licenseUrl} target="_blank" rel="noreferrer">{credit.license}</a></small>}
      {lightbox && (
        <div className="photo-lightbox" role="dialog" aria-modal="true" aria-label={`${auction.title} photos`} onClick={() => setLightbox(false)}>
          <button className="photo-lightbox__close" type="button" onClick={() => setLightbox(false)} aria-label="Close photo viewer">×</button>
          <button className="photo-lightbox__arrow photo-lightbox__arrow--left" type="button" onClick={(event) => { event.stopPropagation(); move(-1); }} aria-label="Previous photo">‹</button>
          <AuctionPhoto auction={auction} src={currentSource} className="photo-lightbox__image" onClick={(event) => event.stopPropagation()} onLoad={() => markAvailable(activeIndex)} onError={() => setAvailable((current) => current.filter((index) => index !== activeIndex))} />
          <button className="photo-lightbox__arrow photo-lightbox__arrow--right" type="button" onClick={(event) => { event.stopPropagation(); move(1); }} aria-label="Next photo">›</button>
          <span className="photo-lightbox__caption">{auction.title} · {activeIndex + 1} of {sources.length}</span>
        </div>
      )}
    </>
  );
}

function currentPhotoFile(sources, index) {
  return (sources[index] || '').split('/').pop();
}

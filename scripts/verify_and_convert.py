import json, pathlib, urllib.request

def verify_attribution(json_path):
    with open(json_path, 'r', encoding='utf-8') as f:
        data = json.load(f)
    changed = False
    report = []
    for slug, entries in data.items():
        for entry in entries:
            url = entry.get('sourceUrl')
            if not url:
                entry['verification'] = 'UNVERIFIED'
                report.append(f"{slug}:{entry.get('file','?')} missing sourceUrl -> UNVERIFIED")
                changed = True
                continue
            try:
                req = urllib.request.Request(url, method='HEAD')
                with urllib.request.urlopen(req, timeout=10) as resp:
                    if resp.status == 200:
                        entry['verification'] = 'VERIFIED'
                        report.append(f"{slug}:{entry.get('file','?')} verified")
                    else:
                        entry['verification'] = 'UNVERIFIED'
                        report.append(f"{slug}:{entry.get('file','?')} HTTP {resp.status} -> UNVERIFIED")
                changed = True
            except Exception as e:
                entry['verification'] = 'UNVERIFIED'
                report.append(f"{slug}:{entry.get('file','?')} error {e} -> UNVERIFIED")
                changed = True
    if changed:
        with open(json_path, 'w', encoding='utf-8') as f:
            json.dump(data, f, indent=2, ensure_ascii=False)
    return report

def convert_to_webp(image_dir):
    from PIL import Image
    report = []
    for jpg_path in pathlib.Path(image_dir).glob('*.jpg'):
        webp_path = jpg_path.with_suffix('.webp')
        try:
            with Image.open(jpg_path) as im:
                im.save(webp_path, 'WEBP', lossless=True)
                # verify dimensions
                with Image.open(webp_path) as w:
                    if w.size != im.size:
                        report.append(f"{jpg_path.name}: size mismatch after conversion")
                    else:
                        report.append(f"{jpg_path.name} -> {webp_path.name} OK (size {w.size})")
        except Exception as e:
            report.append(f"{jpg_path.name} conversion error: {e}")
    return report

def main():
    project_root = pathlib.Path(__file__).parents[1]  # scripts/ -> project root
    credits_path = project_root / 'frontend' / 'public' / 'auction-images' / 'photo-credits.json'
    images_dir = project_root / 'frontend' / 'public' / 'auction-images'
    attrib_report = verify_attribution(str(credits_path))
    print('\n'.join(attrib_report))
    webp_report = convert_to_webp(str(images_dir))
    print('\n'.join(webp_report))

if __name__ == '__main__':
    main()

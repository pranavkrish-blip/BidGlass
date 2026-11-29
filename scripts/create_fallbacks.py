import json, pathlib

project_root = pathlib.Path(__file__).parents[1]
seed_paths = [project_root/'reference'/'seed'/'auctions.json', project_root/'reference'/'seed'/'auctions-extra.json']
categories = set()
for sp in seed_paths:
    with open(sp, 'r', encoding='utf-8') as f:
        data = json.load(f)
        for item in data:
            categories.add(item.get('category', 'Uncategorized'))

fallback_dir = project_root/'frontend'/'public'/'auction-images'/'fallbacks'
fallback_dir.mkdir(parents=True, exist_ok=True)

svg_template = '''<svg xmlns="http://www.w3.org/2000/svg" width="400" height="300" viewBox="0 0 400 300">
  <rect width="400" height="300" fill="#ddd" />
  <text x="200" y="150" font-size="24" text-anchor="middle" fill="#555" dy=".3em">{category}</text>
</svg>'''

for cat in sorted(categories):
    filename = f"fallback-{cat.lower().replace(' ','-')}.svg"
    path = fallback_dir/filename
    if not path.exists():
        path.write_text(svg_template.format(category=cat), encoding='utf-8')
        print(f"Created {path.name}")
    else:
        print(f"Exists {path.name}")

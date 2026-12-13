"""Inspect public catalog IDs and qualifier structure without publishing a ratings dump."""
import json
import urllib.request

base = 'https://www.wikidata.org/'
urls = [
    'w/api.php?action=wbgetentities&format=json&props=claims&maxlag=5&ids=Q3500392',
    'wiki/Special:EntityData/Q3500392.json',
    'w/api.php?action=wbgetentities&format=json&props=claims&maxlag=5&ids=Q3500392%7CQ172241',
]


def value(snak):
    return snak.get('datavalue', {}).get('value')


def inspect(path):
    request = urllib.request.Request(base + path, headers={
        'User-Agent': 'CINEBARMIX/0.1 (https://github.com/hotjuice1)'})
    with urllib.request.urlopen(request, timeout=15) as response:
        print(path, response.status, response.geturl(), response.headers.get('Content-Type'))
        data = json.loads(response.read(8 * 1024 * 1024))
    print('Response:', list(data.keys()), str(data.get('error', ''))[:220])
    for key, entity in data.get('entities', {}).items():
        claims = entity.get('claims', {})
        print(key, 'properties', len(claims))
        for prop in ('P345', 'P2603', 'P4983'):
            print(prop, [value(row['mainsnak']) for row in claims.get(prop, [])])
        for row in claims.get('P444', []):
            qualifiers = row.get('qualifiers', {})
            author = [value(q) for q in qualifiers.get('P447', [])]
            if key == 'Q3500392' and 'maxlag' in path and '%7C' not in path:
                print('Single record', ascii(value(row['mainsnak'])), value(qualifiers['P7887'][0])['amount'])
            print(row['rank'], 'author', author, 'keys', list(qualifiers),
                  'scale', str(value(row['mainsnak']))[-3:])


for url in urls:
    try:
        inspect(url)
    except (OSError, ValueError) as error:
        print(url, str(error)[:220])

"""One public dictionary snapshot at a time, with offline reuse and conditional GET."""
import argparse
import json
import os
from pathlib import Path
from tempfile import TemporaryDirectory
from urllib.parse import urlsplit

import certifi
import scrapy
from protego import Protego
from scrapy.crawler import CrawlerProcess

from lexicon_index import CACHE, FILES, digest, pages, pairs

URLS = {
    'kaikki': 'https://kaikki.org/dictionary/Mongolian/kaikki.org-dictionary-Mongolian.jsonl',
    **{name:f'https://dumps.wikimedia.org/{name}/latest/{name}-latest-pages-articles.xml.bz2'
       for name in ('mnwiktionary','mnwiki')},
}
AGENT = 'ToliDictionaryAudit/1.0'
DELAY = 4


def permitted(status, body, url):
    # A failed or HTML robots response must not unlock a download.
    if status != 200 or not any(line.strip().lower().startswith('user-agent:') for line in body.splitlines()):
        return False
    rules = Protego.parse(body)
    return (rules.can_fetch(url,AGENT) and (rules.crawl_delay(AGENT) or 0) <= DELAY
            and not rules.request_rate(AGENT))


def validators(meta, dest, url):
    if not dest.is_file() or not meta.is_file():
        return {}
    saved = json.loads(meta.read_text())
    if saved['url'] != url or saved['sha256'] != digest(dest):
        return {}
    return {k:v for k,v in [('If-None-Match',saved.get('etag')),
                             ('If-Modified-Since',saved.get('modified'))] if v}


def save_snapshot(name, response, dest, meta):
    # A changed snapshot is staged for inspection. Existing review runs stay reproducible.
    dest.parent.mkdir(parents=True,exist_ok=True)
    with TemporaryDirectory(dir=dest.parent) as folder:
        tmp = Path(folder)/'download'
        tmp.write_bytes(response.body)
        count = sum(1 for _ in (pairs(tmp) if name=='kaikki' else pages(tmp,name)))
        if not count:
            raise ValueError('Empty snapshot')
        sha = digest(tmp)
        changed = dest.exists() and digest(dest) != sha
        if changed:
            dest = dest.with_name(dest.name+'.next')
            meta = meta.with_name(meta.name+'.next')
        os.replace(tmp,dest)
        info = dict(url=response.url,sha256=sha,records=count,
                    etag=response.headers.get(b'ETag',b'').decode('latin1'),
                    modified=response.headers.get(b'Last-Modified',b'').decode('latin1'))
        meta.write_text(json.dumps(info,indent=2)+'\n')
        return 'staged' if changed else 'validated'


class Snapshot(scrapy.Spider):
    name = 'dictionary_snapshot'
    # Explicit Protego gate before the only data request. No redirects or link following.
    custom_settings = {
        'USER_AGENT': AGENT, 'COOKIES_ENABLED':False, 'REDIRECT_ENABLED':False,
        'METAREFRESH_ENABLED':False, 'CONCURRENT_REQUESTS':1, 'DOWNLOAD_DELAY':DELAY,
        'RANDOMIZE_DOWNLOAD_DELAY':False, 'DOWNLOAD_TIMEOUT':120,
        'DOWNLOAD_MAXSIZE':180_000_000, 'DOWNLOAD_WARNSIZE':160_000_000,
        'RETRY_TIMES':1, 'RETRY_HTTP_CODES':[502,504],
        'DOWNLOADER_CLIENTCONTEXTFACTORY':'scrapy.core.downloader.contextfactory.BrowserLikeContextFactory',
        'LOG_LEVEL':'ERROR',
    }

    async def start(self):
        host = urlsplit(self.url).netloc
        yield scrapy.Request(f'https://{host}/robots.txt', callback=self.rules, errback=self.failed,
                             meta={'download_maxsize':1_000_000, 'handle_httpstatus_all':True})

    def failed(self, failure):
        self.result['status'] = 'stopped: '+failure.getErrorMessage()[:150]

    def rules(self, response):
        if not permitted(response.status,response.body.decode('utf8','replace'),self.url):
            self.result['status'] = 'stopped: robots policy missing, denied or unsupported'
            return
        headers = validators(self.meta_file,self.dest,self.url)
        yield scrapy.Request(self.url, callback=self.received, errback=self.failed, headers=headers,
                             meta={'handle_httpstatus_all':True})

    def received(self, response):
        if response.status == 304 and validators(self.meta_file,self.dest,self.url):
            self.result['status'] = 'unchanged'
        elif response.status == 200:
            self.result['status'] = save_snapshot(self.source,response,self.dest,self.meta_file)
        else:
            self.result['status'] = f'stopped: HTTP {response.status}'


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('source',choices=URLS)
    parser.add_argument('--refresh',action='store_true')
    args = parser.parse_args()
    name = args.source
    dest = FILES[name]
    if dest.is_file() and not args.refresh:
        print(f'{name}: local snapshot exists, zero requests')
        return
    CACHE.mkdir(parents=True,exist_ok=True)
    # The macOS system Python and Twisted's bundled OpenSSL can use different roots.
    os.environ.setdefault('SSL_CERT_FILE', certifi.where())
    result = {'status':'stopped: no valid response'}
    process = CrawlerProcess(settings={'LOG_LEVEL':'ERROR'})
    crawler = process.create_crawler(Snapshot)
    process.crawl(crawler, source=name,url=URLS[name],dest=dest,
                  meta_file=CACHE/(name+'.json'),result=result)
    process.start()
    for k in ('downloader/request_count','downloader/response_bytes','downloader/response_status_count/304'):
        result[k] = crawler.stats.get_value(k,0)
    print(json.dumps(result))
    if result['status'].startswith('stopped'):
        raise SystemExit(1)


if __name__ == '__main__':
    main()

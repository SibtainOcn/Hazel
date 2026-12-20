import json
import os
import sys


def ext_of(path):
    return os.path.splitext(path)[1].lower().lstrip('.')


VORBIS = ('opus', 'ogg', 'oga', 'flac')
MP4 = ('m4a', 'mp4', 'm4b')


def first(value):
    if isinstance(value, (list, tuple)):
        value = value[0] if value else ''
    return str(value or '')


def open_file(path):
    import mutagen
    audio = mutagen.File(path)
    if audio is None:
        raise ValueError('unsupported file')
    return audio


def save_id3(tags, path, fresh=False):
    # Keep the file's ID3 version: downloads carry v2.3, which more players read than v2.4.
    if fresh or tags.version < (2, 4, 0):
        tags.update_to_v23()
        tags.save(path, v2_version=3)
    else:
        tags.save(path)


def write(path, text, synced, ext):
    if ext == 'mp3':
        from mutagen.id3 import ID3, ID3NoHeaderError, SYLT, USLT
        fresh = False
        try:
            tags = ID3(path)
        except ID3NoHeaderError:
            tags = ID3()
            fresh = True
        tags.delall('USLT')
        tags.delall('SYLT')
        for key in [k for k in tags.keys() if k.upper().startswith('TXXX:LYRICS')]:
            del tags[key]
        tags.add(USLT(encoding=3, lang='eng', desc='', text=text))
        if synced:
            tags.add(SYLT(encoding=3, lang='eng', format=2, type=1, desc='',
                          text=[(str(t), int(ms)) for ms, t in synced]))
        save_id3(tags, path, fresh)
    elif ext in MP4:
        from mutagen.mp4 import MP4 as Mp4
        audio = Mp4(path)
        if audio.tags is None:
            audio.add_tags()
        audio.tags['\xa9lyr'] = [text]
        audio.save()
    elif ext in VORBIS:
        audio = open_file(path)
        for key in ('UNSYNCEDLYRICS', 'unsyncedlyrics'):
            if key in audio:
                del audio[key]
        audio['LYRICS'] = [text]
        audio.save()
    else:
        raise ValueError('cannot embed in .' + ext)


def remove(path, ext):
    if ext == 'mp3':
        from mutagen.id3 import ID3, ID3NoHeaderError
        try:
            tags = ID3(path)
        except ID3NoHeaderError:
            return
        tags.delall('USLT')
        tags.delall('SYLT')
        for key in [k for k in tags.keys() if k.upper().startswith('TXXX:LYRICS')]:
            del tags[key]
        save_id3(tags, path)
    elif ext in MP4:
        from mutagen.mp4 import MP4 as Mp4
        audio = Mp4(path)
        if audio.tags is not None and '\xa9lyr' in audio.tags:
            del audio.tags['\xa9lyr']
            audio.save()
    elif ext in VORBIS:
        audio = open_file(path)
        changed = False
        for key in list(audio.keys()):
            if key.upper() in ('LYRICS', 'UNSYNCEDLYRICS'):
                del audio[key]
                changed = True
        if changed:
            audio.save()
    else:
        raise ValueError('cannot embed in .' + ext)


def read(path):
    ext = ext_of(path)
    if ext == 'mp3':
        from mutagen.id3 import ID3, ID3NoHeaderError
        try:
            tags = ID3(path)
        except ID3NoHeaderError:
            return None
        sylt = tags.getall('SYLT')
        lines = []
        if sylt and sylt[0].format == 2:
            lines = [[int(ms), str(t)] for t, ms in sylt[0].text]
        uslt = tags.getall('USLT')
        text = str(uslt[0].text) if uslt else ''
        if not text:
            # ffmpeg keeps an mp3's lyrics as a TXXX frame when it copies the file.
            for key in tags.keys():
                if key.upper().startswith('TXXX:LYRICS'):
                    text = first(tags[key].text)
                    break
        return {'text': text, 'synced': lines} if text or lines else None
    audio = open_file(path)
    if ext in MP4:
        text = first((audio.tags or {}).get('\xa9lyr'))
    elif ext in VORBIS:
        text = ''
        for key in ('LYRICS', 'UNSYNCEDLYRICS'):
            text = first(audio.get(key)) or first(audio.get(key.lower()))
            if text:
                break
    else:
        return None
    return {'text': text, 'synced': []} if text else None


def song(path):
    audio = open_file(path)
    length = int(getattr(audio.info, 'length', 0) or 0)
    ext = ext_of(path)
    if ext == 'mp3':
        from mutagen.easyid3 import EasyID3
        try:
            tags = EasyID3(path)
        except Exception:
            tags = {}
        get = lambda k: first(tags.get(k))
        return {'title': get('title'), 'artist': get('artist'), 'album': get('album'), 'duration': length}
    tags = audio.tags or {}
    if ext in MP4:
        get = lambda k: first(tags.get(k))
        return {'title': get('\xa9nam'), 'artist': get('\xa9ART'), 'album': get('\xa9alb'), 'duration': length}
    get = lambda k: first(tags.get(k) or tags.get(k.upper()))
    return {'title': get('title'), 'artist': get('artist'), 'album': get('album'), 'duration': length}


def safely(path, change):
    # Tags are changed on a copy that then takes the file's place, so a run stopped midway
    # leaves the song as it was.
    import shutil
    temp = path + PART
    try:
        shutil.copyfile(path, temp)
        change(temp, ext_of(path))
        with open(temp, 'rb+') as f:
            os.fsync(f.fileno())
        os.replace(temp, path)
    finally:
        if os.path.exists(temp):
            os.remove(temp)


PART = '.lyrics.part'


def main():
    req = json.loads(sys.stdin.read())
    op, path = req['op'], req['path']
    try:
        if op == 'write':
            text, synced = req.get('text') or '', req.get('synced') or []
            safely(path, lambda p, ext: write(p, text, synced, ext))
            out = {'ok': True}
        elif op == 'remove':
            safely(path, remove)
            out = {'ok': True}
        elif op == 'read':
            out = {'ok': True, 'result': read(path)}
        elif op == 'song':
            out = {'ok': True, 'result': song(path)}
        else:
            out = {'ok': False, 'error': 'unknown op'}
    except Exception as e:
        out = {'ok': False, 'error': type(e).__name__}
    sys.stdout.write(json.dumps(out))


main()

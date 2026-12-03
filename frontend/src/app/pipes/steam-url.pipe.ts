import { Pipe, PipeTransform, inject } from '@angular/core';
import { DomSanitizer, SafeUrl } from '@angular/platform-browser';

export type SteamUrlKind = 'run' | 'store';

/**
 * Builds a steam:// protocol link for a Steam app ID.
 *   run   -> steam://run/<appId>   (launches / installs the game in the Steam client)
 *   store -> steam://store/<appId> (opens the store page inside the Steam client)
 *
 * Angular's sanitizer rewrites unknown schemes to "unsafe:...", so the URL is
 * explicitly trusted. This is safe because only a validated numeric app ID is
 * ever interpolated.
 */
@Pipe({ name: 'steamUrl', standalone: true })
export class SteamUrlPipe implements PipeTransform {
  private readonly sanitizer = inject(DomSanitizer);

  transform(appId: number | string | null | undefined, kind: SteamUrlKind = 'run'): SafeUrl | null {
    const id = Number(appId);
    if (!Number.isInteger(id) || id <= 0) {
      return null;
    }
    return this.sanitizer.bypassSecurityTrustUrl(`steam://${kind}/${id}`);
  }
}

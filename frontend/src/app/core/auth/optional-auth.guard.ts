import { inject } from '@angular/core';
import { CanActivateFn } from '@angular/router';

import { AuthService } from './auth.service';

/** Ensures auth is initialized but does not require a signed-in user. */
export const optionalAuthGuard: CanActivateFn = async () => {
  await inject(AuthService).init();
  return true;
};

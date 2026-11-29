const backendOrigin = (process.env.BIDGLASS_API_ORIGIN || '').trim().replace(/\/+$/, '');

if (backendOrigin && !/^https:\/\/[^/]+$/i.test(backendOrigin)) {
  throw new Error('BIDGLASS_API_ORIGIN must be an HTTPS origin without a path.');
}

const rewrites = backendOrigin
  ? [
      { source: '/api/:path*', destination: backendOrigin + '/api/:path*' },
      { source: '/oauth2/:path*', destination: backendOrigin + '/oauth2/:path*' },
      { source: '/login/oauth2/:path*', destination: backendOrigin + '/login/oauth2/:path*' },
    ]
  : [];

export const config = { rewrites };

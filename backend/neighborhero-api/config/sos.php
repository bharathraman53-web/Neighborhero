<?php
declare(strict_types=1);

return [
    /*
    |--------------------------------------------------------------------------
    | NeighborHero SOS Lifecycle & Live Tracking Configuration
    |--------------------------------------------------------------------------
    */

    // Unanswered ACTIVE SOS alerts without an assigned helper expire after this duration.
    'expiration_minutes' => (int)(getenv('SOS_EXPIRATION_MINUTES') ?: 60),

    // Live helper coordinates older than this threshold are flagged is_stale = true (3 minutes default).
    'location_stale_seconds' => (int)(getenv('SOS_LOCATION_STALE_SECONDS') ?: 180),
];

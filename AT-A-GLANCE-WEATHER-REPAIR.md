# At a Glance weather repair

## Incident

On 13 November 2026, the Google At a Glance widget on the Xiaomi 14 showed the date but no weather. The investigation checked whether Gappuccino caused the problem and repaired Google's stored refresh state through rooted ADB.

## Confirmed cause

The phone's date had been manually advanced by two weeks while attempting to refresh Play Integrity status. Google recorded resource-access timestamps using that future date. Returning the phone to the correct date left those stored timestamps ahead of the clock.

Google's background policy then blocked requests needed to refresh the widget. Its existing weather record expired, leaving the widget with only the date.

The manual date change was confirmed by the phone's owner after the repair. The investigation did not assess whether advancing the date refreshed Play Integrity status.

## Findings

| Check | Observation |
| --- | --- |
| Widget configuration | Weather was enabled. |
| Google Search | A normal weather search successfully retrieved the current local forecast. |
| Gappuccino isolation | Weather remained missing with Google temporarily removed from Gappuccino's LSPosed scope and its processes restarted. |
| Location permission | Google had foreground location access. Temporarily granting background access alone did not restore weather. |
| Cached forecast | The widget's `weather_current` record contained weather dated 6 November 2026. |
| Widget logs | Google reported `Weather card is null`. |
| Fetch logs | After invalidating the stale weather record, Google reported `Cannot invoke data source due to background policy`. |
| Stored background state | Resource IDs `1` and `2` had timestamps dated 27 November 2026 at 21:49:11, ahead of the correct device date. |

These results pointed to Google's persisted background-refresh state as the immediate cause. Gappuccino's Google hooks could be restored while the repaired widget continued to display weather.

## Repair performed

1. Backed up the affected state before making targeted changes.
2. Tested Google's built-in weather scheduling flag `45390995`. This did not restore the widget, so the experimental override was removed.
3. Backed up and invalidated only the stale `weather_current` row in Google's proactive-content database. This exposed the background-policy error during the replacement fetch.
4. Inspected `BackgroundRefreshState.pb` and corrected the two future resource-access timestamps to one hour before the current device time.
5. Restarted Google and requested a widget refresh. Google's native fetch created a fresh weather record at approximately 16:35 on 13 November 2026.
6. Verified that Google rewrote the two resource timestamps to 13 November 2026 at 16:35:17 and that the home-screen widget displayed **Light rain, 18°C**.
7. Restored Google's original foreground-only location permission and Gappuccino's original LSPosed scope.
8. Restarted Google again and confirmed that weather remained visible.

A further immediate-refetch probe encountered Google's background policy again after the successful fetch. The newly fetched weather row was restored from its backup, and the final widget display was verified. That probe did not establish whether normal scheduled refreshes would succeed later.

### Affected files

The paths below apply to the investigated installation. Account slot `2` is specific to this device's Google app data.

```text
/data/user/0/com.google.android.googlequicksearchbox/files/accounts/2/BackgroundRefreshState.pb
/data/user/0/com.google.android.googlequicksearchbox/files/accounts/2/proactive-content-database.db
```

The repaired database row had `feature_type=1` and `id='weather_current'` in the `stored_elements` table.

## Persistence and remaining verification

The repair updated Google's stored state on the phone and survived Google app restarts. The final configuration uses the original location permission and module scope. Temporary diagnostics were cleaned up after validation.

Future automatic weather refreshes and persistence through a phone reboot were not verified during this session. The repair does not prevent a later manual clock change from creating future-dated state again.

## What to do afterward

No further action is currently required. Keep the phone's date and time accurate and use automatic date and time. Avoid advancing the system clock to refresh Play Integrity status, because apps can retain timestamps after the clock is corrected.

If weather disappears again, check the device clock and Google's stored background-refresh timestamps before attempting broader resets.

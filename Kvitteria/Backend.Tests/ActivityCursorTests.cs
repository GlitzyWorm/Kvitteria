using Backend.Features.Activity;

namespace Backend.Tests;

public class ActivityCursorTests
{
	[Fact]
	public void Round_trips_through_its_string()
	{
		ActivityCursor cursor = ActivityCursor.Bound(new DateTime(2026, 12, 20, 18, 0, 0, DateTimeKind.Utc));

		Assert.True(ActivityCursor.TryParse(cursor.ToString(), out ActivityCursor parsed));
		Assert.Equal(cursor, parsed);
		Assert.Equal(DateTimeKind.Utc, parsed.Utc.Kind);
	}

	[Fact]
	public void Is_written_as_v1_and_ticks()
	{
		DateTime utc = new(2026, 1, 2, 3, 4, 5, DateTimeKind.Utc);

		Assert.Equal("v1." + utc.Ticks, new ActivityCursor(utc).ToString());
	}

	[Theory]
	[InlineData(null)]
	[InlineData("")]
	[InlineData("v1.")]
	[InlineData("v1")]
	[InlineData("v2.638000000000000000")]
	[InlineData("V1.638000000000000000")]
	[InlineData("638000000000000000")]
	[InlineData("v1.-1")]
	[InlineData("v1.+1")]
	[InlineData("v1. 1")]
	[InlineData("v1.1 ")]
	[InlineData(" v1.1")]
	[InlineData("v1.1.5")]
	[InlineData("v1.12a")]
	[InlineData("v1.99999999999999999999")]
	[InlineData("v1.9223372036854775807")]
	public void Rejects_malformed_values(string? value) => Assert.False(ActivityCursor.TryParse(value, out _));

	[Fact]
	public void Accepts_the_smallest_value()
	{
		Assert.True(ActivityCursor.TryParse("v1.0", out ActivityCursor cursor));
		Assert.Equal(DateTime.MinValue.Ticks, cursor.Utc.Ticks);
	}

	[Fact]
	public void The_bound_trails_the_present_by_thirty_seconds()
	{
		DateTime now = new(2026, 12, 20, 18, 0, 0, DateTimeKind.Utc);

		Assert.Equal(TimeSpan.FromSeconds(30), ActivityCursor.Margin);
		Assert.Equal(now.AddSeconds(-30), ActivityCursor.Bound(now).Utc);
	}

	[Fact]
	public void The_bound_is_truncated_to_microseconds()
	{
		DateTime now = new DateTime(2026, 12, 20, 18, 0, 0, DateTimeKind.Utc).AddTicks(12_345_678);

		DateTime bound = ActivityCursor.Bound(now).Utc;

		Assert.Equal(0, bound.Ticks % TimeSpan.TicksPerMicrosecond);
		Assert.Equal(now.AddTicks(-8).AddSeconds(-30), bound);
	}

	[Fact]
	public void A_local_time_is_converted_to_utc()
	{
		DateTime utc = new(2026, 6, 1, 12, 0, 0, DateTimeKind.Utc);

		Assert.Equal(ActivityCursor.Bound(utc), ActivityCursor.Bound(utc.ToLocalTime()));
	}
}

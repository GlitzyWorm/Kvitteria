using System.Globalization;
namespace Backend.Features.Activity;

/// <summary>
/// The position a client reads activity from: one server-clock instant, written <c>v1.</c> plus its UTC
/// ticks. Opaque to the client, so the phone's clock never matters.
/// <para>
/// A request selects rows with <c>since &lt; stamp ≤ bound</c> and answers <see cref="Bound"/> as the next
/// cursor. Half-open on one value needs no tie-breaker: a row equal to the bound is taken now and excluded
/// next time. The bound trails the present by <see cref="Margin"/>, so a row stamped before a request but
/// committed after it is still returned by a later one.
/// </para>
/// </summary>
public readonly record struct ActivityCursor(DateTime Utc)
{
	private const string Prefix = "v1.";

	/// <summary>Far above an ingestion transaction, and invisible next to a 15-minute check.</summary>
	public static readonly TimeSpan Margin = TimeSpan.FromSeconds(30);

	/// <summary>
	/// <paramref name="now"/> truncated to microseconds, which is what Postgres stores, less the margin. A bound
	/// with sub-microsecond ticks would make <c>≤ bound</c> and <c>&gt; bound</c> disagree with the stored row.
	/// </summary>
	public static ActivityCursor Bound(DateTime now)
	{
		DateTime utc = now.ToUniversalTime();
		long ticks = utc.Ticks - utc.Ticks % TimeSpan.TicksPerMicrosecond;
		return new ActivityCursor(new DateTime(ticks, DateTimeKind.Utc) - Margin);
	}

	/// <summary>Strictly <c>v1.</c> followed by digits only: no sign, no whitespace, within DateTime's range.</summary>
	public static bool TryParse(string? value, out ActivityCursor cursor)
	{
		cursor = default;

		if (value == null || !value.StartsWith(Prefix, StringComparison.Ordinal) || value.Length == Prefix.Length)
			return false;

		ReadOnlySpan<char> digits = value.AsSpan(Prefix.Length);

		foreach (char c in digits)
			if (c is < '0' or > '9')
				return false;

		if (!long.TryParse(digits, NumberStyles.None, CultureInfo.InvariantCulture, out long ticks)
		    || ticks > DateTime.MaxValue.Ticks)
			return false;

		cursor = new ActivityCursor(new DateTime(ticks, DateTimeKind.Utc));
		return true;
	}

	public override string ToString() => Prefix + Utc.Ticks.ToString(CultureInfo.InvariantCulture);
}

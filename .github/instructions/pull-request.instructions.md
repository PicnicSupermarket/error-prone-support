# Pull Request Conventions

This document describes the conventions for creating and formatting pull
requests in this repository. For commit message conventions (which determine
the PR title and suggested commit message), see
[`commit-message.instructions.md`][commit-message].

## PR title

<!-- check: PR title matches the commit message summary (without `(#N)`) -->

The PR title is exactly the commit message summary line, without the `(#N)`
suffix. GitHub appends the PR number automatically on squash-merge.

If this PR comprises multiple commits, generate a new commit message based on
the full diff, as if all changes were part of a single commit.

## Draft status

<!-- check: PR opened by an AI agent is created as a draft, not marked ready for review -->

When an AI agent opens the pull request, open it as a draft (e.g.
`gh pr create --draft`). The agent's owner reviews the changes and confirms
that all checks pass, then marks the PR ready for review. Only at that point
are reviewers requested (see [Reviewers][reviewers]) and maintainers expected
to take a look.

## Label

<!-- check: PR has exactly one label from `.github/release.yml` -->

Assign exactly one label from [`.github/release.yml`][github-release]. Read
that file for the available labels and their release note categories.

## Milestone

<!-- check: PR targets the nearest upcoming milestone -->

Assign the nearest upcoming open milestone. For dependency upgrade PRs with the
`dependencies` label, this is handled automatically by
[`.github/workflows/assign-milestone.yml`][assign-milestone-workflow].

## Reviewers

<!-- check: PR does not manually assign reviewers -->

Do not assign reviewers manually. [`CODEOWNERS`][codeowners] causes GitHub to
automatically request a review from the relevant owners once the PR is marked
ready for review (see [Draft status][draft-status]).

## Description format

<!-- check: PR description contains a suggested commit message in a fenced code block -->
<!-- check: PR description has no other text, unless the PR is stacked, or reviewers need information that does not belong in the commit message -->
<!-- check: Description of a stacked PR starts with `:exclamation: This PR is on top of #{base-pr}. :exclamation:` -->

The description consists of the suggested commit message and, generally,
nothing else:

````
Suggested commit message:
```
{full commit message, initially without the (#N) suffix}
```
````

Only if reviewers need information that does not belong in the commit message,
which is uncommon, add it below the code block.

The [commit message suggestion workflow][suggest-commit-message-workflow] adds
the ` (#N)` suffix once the PR is created. For PRs from forks, add it manually.
The workflow fails if the suggested commit message is not properly formatted.

If the PR is stacked, meaning that it targets the branch of another PR, start
the description with the following line, followed by a blank line:

```
:exclamation: This PR is on top of #{base-pr}. :exclamation:
```

Once the base PR is merged, either drop this line, or strike it through by
placing it between `~` characters.

If later changes affect the PR's scope, update its title and suggested commit
message.

[assign-milestone-workflow]: ../workflows/assign-milestone.yml
[codeowners]: ../CODEOWNERS
[commit-message]: commit-message.instructions.md
[draft-status]: #draft-status
[github-release]: ../release.yml
[reviewers]: #reviewers
[suggest-commit-message-workflow]: ../workflows/suggest-commit-message.yml
